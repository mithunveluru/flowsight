package com.flowsight.service;

import com.flowsight.analytics.CsvParserService;
import com.flowsight.analytics.TransactionIngestionPipeline;
import com.flowsight.dto.transaction.*;
import com.flowsight.entity.*;
import com.flowsight.exception.FlowsightException;
import com.flowsight.exception.ResourceNotFoundException;
import com.flowsight.merchant.MerchantResolver;
import com.flowsight.merchant.MerchantRuleService;
import com.flowsight.ml.categorization.CategoryReviewQueue;
import com.flowsight.ml.categorization.CategorySource;
import com.flowsight.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final TransactionIngestionPipeline ingestionPipeline;
    private final CsvParserService csvParserService;
    private final UserService userService;
    private final AuditLogService    auditLogService;
    private final com.flowsight.security.RateLimiter rateLimiter;
    private final MerchantRuleService merchantRules;
    private final CategoryReviewQueue reviewQueue;

    // explicit CSV ceiling, below the global multipart limit
    private static final long MAX_CSV_BYTES = 5L * 1024 * 1024; // 5 MB
    // content types clients attach to .csv; the extension check is the real gate
    private static final Set<String> ALLOWED_CSV_CONTENT_TYPES = Set.of(
        "text/csv", "application/csv", "text/plain",
        "application/vnd.ms-excel", "application/octet-stream");

    @Transactional
    public TransactionResponse create(CreateTransactionRequest request, UUID userId) {
        User user = userService.findById(userId);
        Transaction tx = ingestionPipeline.processManual(request, user);
        return toResponse(transactionRepository.save(tx));
    }

    public Page<TransactionResponse> list(
        UUID userId,
        TransactionCategory category,
        LocalDate startDate,
        LocalDate endDate,
        Pageable pageable
    ) {
        return transactionRepository
            .findWithFilters(userId, category, startDate, endDate, pageable)
            .map(this::toResponse);
    }

    public TransactionResponse getById(UUID id, UUID userId) {
        return toResponse(findOwnedOrThrow(id, userId));
    }

    @Transactional
    public TransactionResponse update(UUID id, UUID userId, UpdateTransactionRequest request) {
        Transaction tx = findOwnedOrThrow(id, userId);
        MerchantRuleService.Before before = MerchantRuleService.Before.of(tx);

        if (request.getAmount() != null)          tx.setAmount(request.getAmount());
        if (request.getCurrency() != null)         tx.setCurrency(request.getCurrency().toUpperCase());
        if (request.getTransactionDate() != null)  tx.setTransactionDate(request.getTransactionDate());
        if (request.getDescription() != null)      tx.setDescription(request.getDescription());
        if (request.getMerchant() != null) {
            // keep what the merchant was resolved from before the user's name replaces it
            if (tx.getMerchantRaw() == null) tx.setMerchantRaw(tx.getMerchant());
            tx.setMerchant(request.getMerchant().trim());
        }
        if (request.getType() != null)              tx.setType(request.getType());
        if (request.getNotes() != null)             tx.setNotes(request.getNotes());
        if (request.getReviewed() != null)          tx.setReviewed(request.getReviewed());

        // category override marks reviewed
        if (request.getCategory() != null) {
            tx.setCategory(request.getCategory());
            tx.setConfidenceScore(BigDecimal.ONE);
            tx.setReviewed(true);
            tx.setCategorySource(CategorySource.USER);
            tx.setCategoryModelVersion(null);
            tx.setCategoryAlternatives(null);
        }

        Transaction saved = transactionRepository.save(tx);
        TransactionResponse response = toResponse(saved);
        response.setRuleSuggestion(merchantRules.recordCorrection(userId, saved, before));
        return response;
    }

    /** The user's unreviewed transactions the categorizer is least sure about, least sure first. */
    @Transactional(readOnly = true)
    public List<TransactionResponse> reviewQueue(UUID userId, int limit) {
        return reviewQueue.mostUncertain(userId, limit).stream().map(this::toResponse).toList();
    }

    @Transactional
    public void delete(UUID id, UUID userId) {
        Transaction tx = findOwnedOrThrow(id, userId);
        transactionRepository.delete(tx);
    }

    @Transactional
    public BulkImportResult importCsv(MultipartFile file, UUID userId) throws IOException {
        rateLimiter.checkUploadAttempt(userId.toString());
        validateCsvUpload(file);

        User user = userService.findById(userId);
        CsvParserService.ParseResult parsed = csvParserService.parse(file);

        List<Transaction> toSave = new ArrayList<>();
        List<String> errors = new ArrayList<>(parsed.getErrors());
        MerchantResolver.Session merchants = ingestionPipeline.csvSession(user);
        int rowNum = 0;

        for (CsvParserService.CsvRow row : parsed.getRows()) {
            rowNum++;
            try {
                Transaction tx = ingestionPipeline.processCsvRow(row, user, merchants);
                toSave.add(tx);
            } catch (Exception e) {
                errors.add("Row " + rowNum + ": " + e.getMessage());
                log.debug("Failed to process CSV row {}: {}", rowNum, e.getMessage());
            }
        }

        transactionRepository.lock("csv-import:" + userId);
        int duplicates = dropAlreadyImported(userId, toSave);

        ingestionPipeline.refineCategories(user, toSave);
        List<Transaction> saved = transactionRepository.saveAll(toSave);

        // imported range + total: UI links the user to the right analytics view
        LocalDate firstDate = null;
        LocalDate lastDate  = null;
        BigDecimal totalImported = BigDecimal.ZERO;
        for (Transaction tx : saved) {
            LocalDate d = tx.getTransactionDate();
            if (firstDate == null || d.isBefore(firstDate)) firstDate = d;
            if (lastDate  == null || d.isAfter(lastDate))    lastDate  = d;
            if (tx.getAmount() != null) totalImported = totalImported.add(tx.getAmount());
        }

        log.info(
            "CSV import for user {}: {} imported, {} duplicates, {} errors, range {}..{}",
            userId, saved.size(), duplicates, errors.size(), firstDate, lastDate
        );
        auditLogService.log(user, AuditLogService.ACTION_CSV_IMPORTED, "Transactions", null,
            Map.of("imported", saved.size(), "duplicates", duplicates, "skipped", errors.size()));

        return BulkImportResult.builder()
            .totalRows(parsed.getRows().size() + parsed.getErrors().size())
            .imported(saved.size())
            .skipped(errors.size())
            .duplicates(duplicates)
            .errors(errors)
            .firstTransactionDate(firstDate)
            .lastTransactionDate(lastDate)
            .totalAmountImported(totalImported)
            .build();
    }

    // Importing the same file, or an overlapping one, must not double the money. Counted rather than
    // matched one to one, so two identical coffees on one day both survive a first import.
    private int dropAlreadyImported(UUID userId, List<Transaction> incoming) {
        if (incoming.isEmpty()) return 0;
        LocalDate from = incoming.stream().map(Transaction::getTransactionDate).min(LocalDate::compareTo).orElseThrow();
        LocalDate to   = incoming.stream().map(Transaction::getTransactionDate).max(LocalDate::compareTo).orElseThrow();

        Map<RowKey, Integer> onRecord = new HashMap<>();
        for (Transaction tx : transactionRepository.findInRange(userId, from, to)) {
            onRecord.merge(RowKey.of(tx), 1, Integer::sum);
        }
        int before = incoming.size();
        incoming.removeIf(tx -> {
            Integer left = onRecord.computeIfPresent(RowKey.of(tx), (k, n) -> n - 1);
            return left != null && left >= 0;
        });
        return before - incoming.size();
    }

    private record RowKey(LocalDate date, TransactionType type, BigDecimal amount, String description) {
        static RowKey of(Transaction tx) {
            String text = tx.getDescription() == null ? "" : tx.getDescription().trim().toLowerCase(Locale.ROOT);
            return new RowKey(tx.getTransactionDate(), tx.getType(), tx.getAmount().stripTrailingZeros(), text);
        }
    }

    // validate before parsing: non-empty, size cap, .csv extension, known content type
    private void validateCsvUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new FlowsightException("CSV file is empty", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_CSV_BYTES) {
            throw new FlowsightException(
                "CSV exceeds the 5 MB limit (" + (file.getSize() / 1024 / 1024) + " MB uploaded)",
                HttpStatus.BAD_REQUEST);
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new FlowsightException(
                "Only .csv files are accepted for import", HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        }
        String contentType = file.getContentType();
        if (contentType != null
            && !ALLOWED_CSV_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new FlowsightException(
                "Unsupported content type for CSV import: " + contentType,
                HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        }
    }

    private Transaction findOwnedOrThrow(UUID id, UUID userId) {
        return transactionRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Transaction", id));
    }

    private TransactionResponse toResponse(Transaction tx) {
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
            .categorySource(tx.getCategorySource())
            .categoryModelVersion(tx.getCategoryModelVersion())
            .categoryAlternatives(tx.getCategoryAlternatives())
            .notes(tx.getNotes())
            .reviewed(tx.isReviewed())
            .createdAt(tx.getCreatedAt())
            .build();
    }
}
