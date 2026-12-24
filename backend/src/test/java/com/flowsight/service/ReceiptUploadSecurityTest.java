package com.flowsight.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowsight.analytics.CategorizationService;
import com.flowsight.analytics.NormalizationService;
import com.flowsight.entity.Role;
import com.flowsight.entity.User;
import com.flowsight.exception.FlowsightException;
import com.flowsight.merchant.MerchantResolver;
import com.flowsight.ml.FeedbackService;
import com.flowsight.ml.categorization.TransactionCategorizer;
import com.flowsight.ocr.ReceiptExtractionService;
import com.flowsight.ocr.ReceiptParserService;
import com.flowsight.repository.ReceiptRepository;
import com.flowsight.repository.TransactionRepository;
import com.flowsight.security.RateLimiter;
import com.flowsight.storage.ReceiptImageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

// Security regression tests for the receipt upload boundary.
class ReceiptUploadSecurityTest {

    private ReceiptRepository      receiptRepository;
    private TransactionRepository  transactionRepository;
    private ReceiptImageService    images;
    private ReceiptService         receiptService;
    private User user;

    @BeforeEach
    void setUp() {
        receiptRepository     = mock(ReceiptRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        images                = mock(ReceiptImageService.class);

        com.flowsight.service.ReceiptQuotaService quotaService =
            mock(com.flowsight.service.ReceiptQuotaService.class); // requireQuotaAvailable is a no-op mock
        RateLimiter rateLimiter = mock(RateLimiter.class);          // checkUploadAttempt is a no-op mock

        receiptService = new ReceiptService(
            receiptRepository,
            transactionRepository,
            images,
            new CategorizationService(),
            new NormalizationService(),
            new ObjectMapper(),
            quotaService,
            mock(AuditLogService.class),
            rateLimiter,
            mock(ReceiptExtractionService.class),
            mock(ReceiptParserService.class),
            mock(FeedbackService.class),
            mock(MerchantResolver.class),
            mock(TransactionCategorizer.class));

        user = User.builder()
            .id(UUID.randomUUID())
            .email("receipt_sec@example.com")
            .passwordHash("$2a$12$hash")
            .role(Role.USER)
            .build();
    }

    @Test
    void spoofedContentType_nonImageBytes_isRejected_neverStored() {
        // Claims to be a PNG but the bytes are an HTML/script payload.
        byte[] notAnImage = "<html><script>alert(1)</script></html>".getBytes();
        MockMultipartFile spoofed = new MockMultipartFile(
            "file", "receipt.png", "image/png", notAnImage);

        assertThatThrownBy(() -> receiptService.processReceipt(spoofed, user))
            .isInstanceOf(FlowsightException.class)
            .hasMessageContaining("does not match a supported image format");

        // The malicious file never reached storage or the database.
        verifyNoInteractions(images);
        verifyNoInteractions(receiptRepository);
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void disallowedMimeType_isRejected() {
        MockMultipartFile pdf = new MockMultipartFile(
            "file", "receipt.pdf", "application/pdf", "%PDF-1.4".getBytes());

        assertThatThrownBy(() -> receiptService.processReceipt(pdf, user))
            .isInstanceOf(FlowsightException.class)
            .hasMessageContaining("Unsupported file type");

        verifyNoInteractions(images);
    }

    @Test
    void oversizedFile_isRejected_beforeReadingBytes() {
        byte[] tooBig = new byte[5 * 1024 * 1024 + 1];
        MockMultipartFile huge = new MockMultipartFile(
            "file", "receipt.png", "image/png", tooBig);

        assertThatThrownBy(() -> receiptService.processReceipt(huge, user))
            .isInstanceOf(FlowsightException.class)
            .hasMessageContaining("5 MB");

        verifyNoInteractions(images);
    }

    @Test
    void emptyFile_isRejected_withBadRequest() {
        MockMultipartFile empty = new MockMultipartFile(
            "file", "receipt.png", "image/png", new byte[0]);

        assertThatThrownBy(() -> receiptService.processReceipt(empty, user))
            .isInstanceOf(FlowsightException.class)
            .satisfies(e -> assertThat(((FlowsightException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST.value()));
    }

    @Test
    void smallFileWithAHugeCanvas_isRejectedBeforeDecoding() throws Exception {
        // header only: a PNG that claims 20000x20000
        java.nio.ByteBuffer png = java.nio.ByteBuffer.allocate(33);
        png.put(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        png.putInt(13).put("IHDR".getBytes()).putInt(20000).putInt(20000).put(new byte[] {1, 0, 0, 0, 0});
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(png.array(), 12, 17);
        png.putInt((int) crc.getValue());

        assertThatThrownBy(() -> receiptService.processReceipt(
                new MockMultipartFile("file", "bomb.png", "image/png", png.array()), user))
            .isInstanceOf(FlowsightException.class).hasMessageContaining("too many pixels");
        verifyNoInteractions(images);
    }
}
