package com.flowsight.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowsight.analytics.CategorizationService;
import com.flowsight.analytics.NormalizationService;
import com.flowsight.analytics.TransactionIngestionPipeline;
import com.flowsight.dto.receipt.OcrExtractionResult;
import com.flowsight.dto.receipt.ReceiptConfirmRequest;
import com.flowsight.dto.receipt.ReceiptLineItem;
import com.flowsight.dto.receipt.ReceiptResponse;
import com.flowsight.dto.transaction.TransactionResponse;
import com.flowsight.entity.*;
import com.flowsight.exception.FlowsightException;
import com.flowsight.exception.OcrException;
import com.flowsight.exception.ResourceNotFoundException;
import com.flowsight.dto.receipt.FieldAssessment;
import com.flowsight.merchant.MerchantResolution;
import com.flowsight.merchant.MerchantResolver;
import com.flowsight.ml.FeedbackCorrection;
import com.flowsight.ml.FeedbackService;
import com.flowsight.ml.FeedbackSource;
import com.flowsight.ml.SubjectType;
import com.flowsight.ml.categorization.CategorySource;
import com.flowsight.ml.categorization.TransactionCategorizer;
import com.flowsight.ocr.ReceiptExtractionService;
import com.flowsight.ocr.ReceiptParserService;
import com.flowsight.repository.ReceiptRepository;
import com.flowsight.repository.TransactionRepository;
import com.flowsight.storage.ReceiptImageCompactor;
import com.flowsight.storage.ReceiptImageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReceiptService {

    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final List<String> ALLOWED_MIME_TYPES =
        List.of("image/jpeg", "image/png", "image/webp", "image/tiff", "image/bmp");

    private static final int MERCHANT_COLUMN = 255;
    private static final int FILE_NAME_COLUMN = 255;
    private static final Duration STALLED_AFTER = Duration.ofMinutes(15);
    private static final BigDecimal FULL_CONFIDENCE = BigDecimal.ONE.setScale(4, RoundingMode.UNNECESSARY);
    // a category from the user's own rule: their earlier choice, but not reviewed for this row
    private static final BigDecimal RULE_CONFIDENCE = new BigDecimal("0.9500");
    private static final int IMAGE_VIEWS_PER_MINUTE = 60;

    private final ReceiptRepository    receiptRepository;
    private final TransactionRepository transactionRepository;
    private final ReceiptImageService  images;
    private final CategorizationService categorizationService;
    private final NormalizationService  normalizationService;
    private final ObjectMapper          objectMapper;
    private final ReceiptQuotaService   quotaService;
    private final AuditLogService       auditLogService;
    private final com.flowsight.security.RateLimiter rateLimiter;
    private final ReceiptExtractionService extractionService;
    // re-parses stored OCR text of receipts processed before structured extraction existed
    private final ReceiptParserService parser;
    private final FeedbackService      feedbackService;
    private final MerchantResolver     merchantResolver;
    private final TransactionCategorizer categorizer;

    // Not transactional on purpose: OCR can take tens of seconds (several Tesseract passes, or an
    // ml-service / vision-model call) and must not hold a pool connection. Each save is its own
    // short transaction. OCR only produces a draft; nothing is booked until confirmReceipt.
    public ReceiptResponse processReceipt(MultipartFile file, User user) throws IOException {
        // quota before OCR/storage so a capped user consumes nothing
        quotaService.requireQuotaAvailable(user);
        rateLimiter.checkUploadAttempt(user.getId().toString());
        validateUpload(file);
        quotaService.reserve(user);

        Receipt receipt = Receipt.builder()
            .user(user)
            .fileName(sanitize(file.getOriginalFilename()))
            .fileSize(file.getSize())
            .mimeType(file.getContentType())
            .status(ReceiptStatus.PENDING)
            .build();
        receipt = receiptRepository.save(receipt);
        auditLogService.log(user, AuditLogService.ACTION_RECEIPT_UPLOADED, "Receipt", receipt.getId().toString());

        // OCR reads the original; only the compacted copy is kept for review
        Path staged;
        try {
            staged = images.stage(file);
        } catch (IOException e) {
            receipt.setStatus(ReceiptStatus.FAILED);
            receipt.setErrorMessage("File storage failed: " + e.getMessage());
            receiptRepository.save(receipt);
            throw e;
        }

        receipt.setStatus(ReceiptStatus.PROCESSING);
        receipt = receiptRepository.save(receipt);

        ReceiptExtractionService.Extraction extraction = null;
        try {
            extraction = extractionService.extract(staged, file.getContentType(),
                ReceiptExtractionService.context(user.getId(), receipt.getId()));
        } catch (OcrException e) {
            log.warn("OCR failed for receipt {}: {}", receipt.getId(), e.getMessage());
        } catch (RuntimeException e) {
            // still a failed read to the user, who can type the values in
            log.error("OCR crashed for receipt {}", receipt.getId(), e);
        } finally {
            images.unstage(staged);
        }

        // kept for failed reads too: the user types the values while looking at the image
        String imageKey = images.keep(file.getBytes(), user.getId(), receipt.getId()).orElse(null);
        if (imageKey != null) {
            receipt.setFilePath(imageKey);
            receipt.setImageExpiresAt(images.draftExpiry(Instant.now()));
        }

        if (extraction == null) {
            receipt.setStatus(ReceiptStatus.FAILED);
            receipt.setErrorMessage("OCR failed: the image could not be read");
            receipt = receiptRepository.save(receipt);
            return toResponse(receipt, null, null);
        }

        OcrExtractionResult result = applyExtraction(receipt, extraction, user.getId());
        // draft only; the transaction is created when the user confirms
        receipt.setStatus(ReceiptStatus.COMPLETED);
        if (!result.isSuccessful()) {
            receipt.setErrorMessage("Could not extract a total amount from the receipt image.");
        }
        receipt = receiptRepository.save(receipt);
        log.debug("Receipt {} extracted by {} decision={}", receipt.getId(), extraction.provider(), result.getDecision());
        return toResponse(receipt, result, null);
    }

    // A restart in the middle of OCR leaves the row open, and the client polls it forever.
    @Scheduled(fixedDelayString = "PT5M")
    public void failStalled() {
        int failed = receiptRepository.failStalled(Instant.now().minus(STALLED_AFTER), Instant.now());
        if (failed > 0) log.warn("Marked {} stalled receipts as failed", failed);
    }

    // Persist a user-reviewed OCR draft as a transaction. Idempotent: the receipt row is locked, so a
    // concurrent second submit waits and then returns the transaction the first one created.
    @Transactional
    public ReceiptResponse confirmReceipt(UUID receiptId, ReceiptConfirmRequest request, User user) {
        Receipt receipt = receiptRepository.findByIdAndUserIdForUpdate(receiptId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Receipt", receiptId));

        // already confirmed: return existing, don't duplicate
        Transaction existing = transactionRepository.findTopByReceiptId(receiptId).orElse(null);
        if (existing != null) {
            log.debug("Receipt {} already confirmed, returning existing transaction {}", receiptId, existing.getId());
            OcrExtractionResult extraction = reconstructExtraction(receipt);
            return toResponse(receipt, extraction, existing);
        }

        Transaction tx = buildTransactionFromConfirm(request, receipt, user);
        transactionRepository.save(tx);

        List<String> corrected = recordCorrections(receipt, request, tx.getCurrency(), user);

        // store the confirmed values on the receipt; predicted_* keep what OCR read
        receipt.setExtractedMerchant(request.getMerchant());
        receipt.setExtractedAmount(request.getAmount());
        receipt.setExtractedDate(request.getDate());
        receipt.setCurrency(tx.getCurrency());
        receipt.setConfirmedAt(Instant.now());
        if (receipt.getFilePath() != null && receipt.getImageDeletedAt() == null) {
            receipt.setImageExpiresAt(images.reviewedExpiry(receipt.getImageExpiresAt(), receipt.getConfirmedAt()));
        }
        receiptRepository.save(receipt);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("correctedFields", corrected);
        if (receipt.getOcrDecision() != null) metadata.put("ocrDecision", receipt.getOcrDecision());
        auditLogService.log(user, AuditLogService.ACTION_RECEIPT_CONFIRMED, "Receipt", receiptId.toString(), metadata);

        log.info("Receipt {} confirmed ({} field(s) corrected)", receiptId, corrected.size());
        OcrExtractionResult extraction = reconstructExtraction(receipt);
        return toResponse(receipt, extraction, tx);
    }

    // One feedback row per field the user changed: what OCR predicted, what the user confirmed.
    private List<String> recordCorrections(Receipt receipt, ReceiptConfirmRequest req, String currency, User user) {
        String predictedMerchant = receipt.getPredictedMerchant() != null ? receipt.getPredictedMerchant() : receipt.getExtractedMerchant();
        BigDecimal predictedAmount = receipt.getPredictedAmount() != null ? receipt.getPredictedAmount() : receipt.getExtractedAmount();
        LocalDate predictedDate = receipt.getPredictedDate() != null ? receipt.getPredictedDate() : receipt.getExtractedDate();
        String predictedCurrency = receipt.getPredictedCurrency();

        List<String> corrected = new ArrayList<>();
        if (!sameText(predictedMerchant, req.getMerchant())) {
            correction(receipt, user, ReceiptParserService.FIELD_MERCHANT, predictedMerchant, req.getMerchant(),
                receipt.getMerchantConfidence(), corrected);
        }
        if (predictedAmount == null || predictedAmount.compareTo(req.getAmount()) != 0) {
            correction(receipt, user, ReceiptParserService.FIELD_AMOUNT, plain(predictedAmount), plain(req.getAmount()),
                receipt.getAmountConfidence(), corrected);
        }
        if (!Objects.equals(predictedDate, req.getDate())) {
            correction(receipt, user, ReceiptParserService.FIELD_DATE, predictedDate == null ? null : predictedDate.toString(),
                req.getDate().toString(), receipt.getDateConfidence(), corrected);
        }
        // receipts read before V17 have no predicted currency (it was always INR)
        if (receipt.getExtractionDetails() != null && !Objects.equals(predictedCurrency, currency)) {
            correction(receipt, user, ReceiptParserService.FIELD_CURRENCY, predictedCurrency, currency,
                receipt.getCurrencyConfidence(), corrected);
        }
        return corrected;
    }

    private void correction(Receipt receipt, User user, String field, String predicted, String confirmed,
                            BigDecimal confidence, List<String> corrected) {
        feedbackService.record(user.getId(), new FeedbackCorrection(SubjectType.RECEIPT, receipt.getId(), field,
            predicted, confirmed, FeedbackSource.RECEIPT_REVIEW, receipt.getOcrModelVersion(),
            confidence == null ? null : confidence.doubleValue()));
        corrected.add(field);
    }

    private static boolean sameText(String a, String b) {
        if (a == null || b == null) return a == null && b == null;
        return a.strip().equalsIgnoreCase(b.strip());
    }

    private static String plain(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    // confirmed receipts carry their transaction, which is how clients tell drafts apart
    public Page<ReceiptResponse> list(UUID userId, Pageable pageable) {
        Page<Receipt> page = receiptRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        List<UUID> ids = page.getContent().stream().map(Receipt::getId).toList();
        Map<UUID, Transaction> confirmed = ids.isEmpty() ? Map.of() : transactionRepository.findByReceiptIdIn(ids).stream()
            .collect(Collectors.toMap(t -> t.getReceipt().getId(), t -> t, (first, second) -> first));
        return page.map(r -> toResponse(r, reconstructExtraction(r), confirmed.get(r.getId())));
    }

    public ReceiptResponse getById(UUID id, UUID userId) {
        Receipt receipt = receiptRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Receipt", id));

        OcrExtractionResult extraction = reconstructExtraction(receipt);
        Transaction tx = transactionRepository.findTopByReceiptId(receipt.getId()).orElse(null);
        return toResponse(receipt, extraction, tx);
    }

    @Transactional
    public void delete(UUID id, UUID userId) {
        Receipt receipt = receiptRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Receipt", id));
        images.delete(receipt.getFilePath());
        receiptRepository.delete(receipt);
    }

    // The review copy; empty when the receipt is not the user's or its image has expired or was lost.
    public Optional<byte[]> findImage(UUID id, UUID userId) {
        rateLimiter.check("receipt-image:" + userId, IMAGE_VIEWS_PER_MINUTE, Duration.ofMinutes(1));
        return receiptRepository.findByIdAndUserId(id, userId)
            .filter(receipt -> ReceiptImageService.isAvailable(receipt, Instant.now()))
            .flatMap(receipt -> images.read(receipt.getFilePath()));
    }

    // Returns the extraction as the review screen shows it, with the merchant resolved.
    private OcrExtractionResult applyExtraction(Receipt receipt, ReceiptExtractionService.Extraction extraction, UUID userId) {
        OcrExtractionResult r = withResolvedMerchant(merchantResolver, extraction.result(), userId);
        String merchant = truncate(r.getMerchant(), MERCHANT_COLUMN);
        receipt.setOcrText(r.getRawText());
        receipt.setOcrProvider(extraction.provider());
        receipt.setOcrModelVersion(truncate(extraction.modelVersion(), 64));
        receipt.setExtractedMerchant(merchant);
        receipt.setExtractedAmount(r.getAmount());
        receipt.setExtractedDate(r.getDate());
        receipt.setCurrency(r.getCurrency());
        receipt.setPredictedMerchant(merchant);
        receipt.setPredictedMerchantRaw(truncate(r.getMerchantRaw(), MERCHANT_COLUMN));
        receipt.setPredictedAmount(r.getAmount());
        receipt.setPredictedDate(r.getDate());
        receipt.setPredictedCurrency(r.getCurrency());
        Map<String, FieldAssessment> fields = r.getFields() != null ? r.getFields() : Map.of();
        receipt.setMerchantConfidence(confidence(fields.get(ReceiptParserService.FIELD_MERCHANT)));
        receipt.setAmountConfidence(confidence(fields.get(ReceiptParserService.FIELD_AMOUNT)));
        receipt.setDateConfidence(confidence(fields.get(ReceiptParserService.FIELD_DATE)));
        receipt.setCurrencyConfidence(confidence(fields.get(ReceiptParserService.FIELD_CURRENCY)));
        receipt.setOcrDecision(r.getDecision() != null ? r.getDecision().name() : null);
        if (r.getConfidence() != null) {
            receipt.setOcrConfidence(BigDecimal.valueOf(r.getConfidence()).setScale(3, RoundingMode.HALF_UP));
        }
        if (r.getLineItems() != null && !r.getLineItems().isEmpty()) {
            try {
                receipt.setLineItemsJson(objectMapper.writeValueAsString(r.getLineItems()));
            } catch (JsonProcessingException e) {
                log.debug("Could not serialize line items for receipt {}", receipt.getId());
            }
        }
        try {
            receipt.setExtractionDetails(objectMapper.writeValueAsString(r.toBuilder().rawText(null).lineItems(null).build()));
        } catch (JsonProcessingException e) {
            log.debug("Could not serialize extraction details for receipt {}", receipt.getId());
        }
        return r;
    }

    // The draft shows the name manual entry and CSV import would store. Resolution must never
    // fail the upload, so any error keeps OCR's merchant. Public so the receipt eval scores the same step.
    public static OcrExtractionResult withResolvedMerchant(MerchantResolver merchantResolver, OcrExtractionResult r, UUID userId) {
        String text = r.getMerchantRaw() != null && !r.getMerchantRaw().isBlank() ? r.getMerchantRaw() : r.getMerchant();
        if (text == null || text.isBlank()) return r;
        try {
            String name = merchantResolver.resolve(userId, text).name();
            return name == null || name.isBlank() ? r : r.toBuilder().merchant(name).build();
        } catch (RuntimeException e) {
            log.warn("Merchant resolution failed for a receipt draft: {}", e.getClass().getSimpleName());
            return r;
        }
    }

    private static BigDecimal confidence(FieldAssessment f) {
        return f == null || f.confidence() == null ? null : BigDecimal.valueOf(f.confidence()).setScale(3, RoundingMode.HALF_UP);
    }

    private static String truncate(String v, int max) {
        return v == null || v.length() <= max ? v : v.substring(0, max);
    }

    private OcrExtractionResult reconstructExtraction(Receipt receipt) {
        List<ReceiptLineItem> items = deserializeLineItems(receipt.getLineItemsJson());
        if (receipt.getExtractionDetails() != null) {
            try {
                OcrExtractionResult details = objectMapper.readValue(receipt.getExtractionDetails(), OcrExtractionResult.class);
                // extracted_* hold the confirmed values after confirmation
                return details.toBuilder()
                    .merchant(receipt.getExtractedMerchant())
                    .amount(receipt.getExtractedAmount())
                    .date(receipt.getExtractedDate())
                    .currency(receipt.getCurrency())
                    .rawText(receipt.getOcrText())
                    .lineItems(items)
                    .build();
            } catch (JsonProcessingException e) {
                log.debug("Could not read extraction details for receipt {}", receipt.getId());
            }
        }
        // structured data present when either field is set
        if (receipt.getExtractedAmount() != null || receipt.getExtractedMerchant() != null) {
            Double conf = receipt.getOcrConfidence() != null
                ? receipt.getOcrConfidence().doubleValue() : null;
            return OcrExtractionResult.builder()
                .merchant(receipt.getExtractedMerchant())
                .amount(receipt.getExtractedAmount())
                .date(receipt.getExtractedDate())
                // receipts read before V17 were always treated as INR
                .currency(receipt.getCurrency() != null ? receipt.getCurrency() : "INR")
                .successful(receipt.getExtractedAmount() != null)
                .rawText(receipt.getOcrText())
                .lineItems(items)
                .confidence(conf)
                .requiresConfirmation(conf != null && conf < 0.45)
                .build();
        }
        // legacy pre-V4: re-parse stored OCR text
        return receipt.getOcrText() != null ? parser.parse(receipt.getOcrText()) : null;
    }

    @SuppressWarnings("unchecked")
    private List<ReceiptLineItem> deserializeLineItems(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json,
                objectMapper.getTypeFactory().constructCollectionType(List.class, ReceiptLineItem.class));
        } catch (Exception e) {
            log.debug("Could not deserialize line items: {}", e.getMessage());
            return List.of();
        }
    }

    // build a transaction from user-confirmed values; merchant and category as in manual entry
    private Transaction buildTransactionFromConfirm(ReceiptConfirmRequest req, Receipt receipt, User user) {
        // notes override the normalized description
        String baseDescription = (req.getNotes() != null && !req.getNotes().isBlank())
            ? req.getNotes()
            : normalizationService.normalize(req.getMerchant());

        MerchantResolution merchant = merchantResolver.resolveTyped(user.getId(), req.getMerchant());

        TransactionCategory category = req.getCategory();
        BigDecimal confidenceScore = FULL_CONFIDENCE;
        CategorySource categorySource = CategorySource.USER;

        if (category == null && merchant.category() != null) {
            category        = merchant.category();
            confidenceScore = RULE_CONFIDENCE;
            categorySource  = CategorySource.PERSONAL;
        } else if (category == null) {
            CategorizationService.CategorizationResult cat = categorizationService.categorize(baseDescription,
                TransactionIngestionPipeline.categorizationMerchant(merchant, req.getMerchant()), req.getAmount());
            category        = cat.getCategory();
            confidenceScore = BigDecimal.valueOf(cat.getConfidence()).setScale(4, RoundingMode.HALF_UP);
            categorySource  = CategorySource.RULES;
        }

        String merchantRaw = receipt.getPredictedMerchantRaw() != null ? receipt.getPredictedMerchantRaw() : req.getMerchant().trim();
        Transaction tx = Transaction.builder()
            .user(user)
            .amount(req.getAmount().setScale(4, RoundingMode.HALF_UP))
            .currency(currencyFor(req, receipt))
            .transactionDate(req.getDate())
            .description(baseDescription)
            .merchant(merchant.name())
            .merchantResolvedBy(merchant.step().name())
            .merchantRaw(merchantRaw)
            .category(category)
            .type(TransactionType.DEBIT)
            .source(TransactionSource.OCR)
            .confidenceScore(confidenceScore)
            .categorySource(categorySource)
            .notes(req.getNotes())
            .rawText(receipt.getOcrText())
            .receipt(receipt)
            // reviewed means the category was; an auto-detected one stays open to the review queue
            .reviewed(req.getCategory() != null)
            .build();
        if (categorySource == CategorySource.RULES) categorizer.refine(user.getId(), List.of(tx));
        return tx;
    }

    // the user's choice, else what OCR detected, else the column's historical default
    private static String currencyFor(ReceiptConfirmRequest req, Receipt receipt) {
        if (req.getCurrency() != null && !req.getCurrency().isBlank()) return req.getCurrency().trim().toUpperCase(java.util.Locale.ROOT);
        if (receipt.getCurrency() != null) return receipt.getCurrency();
        return "INR";
    }

    private void validateUpload(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new FlowsightException("File is empty", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new FlowsightException(
                "File exceeds the 5 MB limit (" + (file.getSize() / 1024 / 1024) + " MB uploaded)",
                HttpStatus.BAD_REQUEST
            );
        }
        String mime = file.getContentType();
        if (mime == null || !ALLOWED_MIME_TYPES.contains(mime)) {
            throw new FlowsightException(
                "Unsupported file type: " + mime + ". Supported: JPEG, PNG, WebP, TIFF, BMP",
                HttpStatus.UNSUPPORTED_MEDIA_TYPE
            );
        }
        // Content-Type is client-controlled and spoofable; sniff magic bytes so a
        // disguised payload (script sent as image/png) never reaches OCR or disk.
        if (!hasAllowedImageSignature(file.getBytes())) {
            throw new FlowsightException(
                "File content does not match a supported image format",
                HttpStatus.UNSUPPORTED_MEDIA_TYPE
            );
        }
        if (ReceiptImageCompactor.isTooLarge(file.getBytes())) {
            throw new FlowsightException(
                "Image has too many pixels. Use a photo of 50 megapixels or less.",
                HttpStatus.BAD_REQUEST
            );
        }
    }

    // magic-byte sniff for the allowed formats
    private boolean hasAllowedImageSignature(byte[] b) {
        if (b == null || b.length < 12) return false;
        // JPEG: FF D8 FF
        if (u(b[0]) == 0xFF && u(b[1]) == 0xD8 && u(b[2]) == 0xFF) return true;
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (u(b[0]) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
            && u(b[4]) == 0x0D && u(b[5]) == 0x0A && u(b[6]) == 0x1A && u(b[7]) == 0x0A) return true;
        // WebP: "RIFF" .... "WEBP"
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return true;
        // TIFF: little-endian "II*\0" or big-endian "MM\0*"
        if (u(b[0]) == 0x49 && u(b[1]) == 0x49 && u(b[2]) == 0x2A && u(b[3]) == 0x00) return true;
        if (u(b[0]) == 0x4D && u(b[1]) == 0x4D && u(b[2]) == 0x00 && u(b[3]) == 0x2A) return true;
        // BMP: "BM"
        if (b[0] == 'B' && b[1] == 'M') return true;
        return false;
    }

    // unsigned byte value (0-255) for signature comparison
    private static int u(byte x) {
        return x & 0xFF;
    }

    private String sanitize(String filename) {
        if (filename == null) return "receipt.jpg";
        String safe = filename.replaceAll("[^a-zA-Z0-9._\\-]", "_");
        return safe.length() <= FILE_NAME_COLUMN ? safe : safe.substring(safe.length() - FILE_NAME_COLUMN);
    }

    private ReceiptResponse toResponse(Receipt receipt, OcrExtractionResult extraction, Transaction tx) {
        TransactionResponse txResponse = tx != null ? toTransactionResponse(tx) : null;
        List<ReceiptLineItem> items = extraction != null ? extraction.getLineItems() : null;

        Double confidence = receipt.getOcrConfidence() != null
            ? receipt.getOcrConfidence().doubleValue() : null;
        boolean requiresConfirmation = extraction != null && extraction.isRequiresConfirmation();

        return ReceiptResponse.builder()
            .id(receipt.getId())
            .fileName(receipt.getFileName())
            .fileSize(receipt.getFileSize())
            .mimeType(receipt.getMimeType())
            .status(receipt.getStatus())
            .ocrText(receipt.getOcrText())
            .errorMessage(receipt.getErrorMessage())
            .extraction(extraction)
            .transaction(txResponse)
            .lineItems(items)
            .ocrProvider(receipt.getOcrProvider())
            .confidence(confidence)
            .requiresConfirmation(requiresConfirmation)
            .currency(receipt.getCurrency())
            .decision(extraction != null ? extraction.getDecision() : null)
            .imageAvailable(ReceiptImageService.isAvailable(receipt, Instant.now()))
            .imageExpiresAt(receipt.getImageExpiresAt())
            .createdAt(receipt.getCreatedAt())
            .build();
    }

    private TransactionResponse toTransactionResponse(Transaction tx) {
        return TransactionResponse.builder()
            .id(tx.getId())
            .amount(tx.getAmount())
            .currency(tx.getCurrency())
            .transactionDate(tx.getTransactionDate())
            .description(tx.getDescription())
            .merchant(tx.getMerchant())
            .merchantResolvedBy(tx.getMerchantResolvedBy())
            .category(tx.getCategory())
            .categoryDisplayName(tx.getCategory() != null ? tx.getCategory().getDisplayName() : null)
            .type(tx.getType())
            .source(tx.getSource())
            .confidenceScore(tx.getConfidenceScore())
            .reviewed(tx.isReviewed())
            .createdAt(tx.getCreatedAt())
            .build();
    }
}
