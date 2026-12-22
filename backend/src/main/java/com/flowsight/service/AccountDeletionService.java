package com.flowsight.service;

import com.flowsight.entity.User;
import com.flowsight.exception.FlowsightException;
import com.flowsight.repository.AuditLogRepository;
import com.flowsight.repository.ReceiptRepository;
import com.flowsight.repository.ReportJobRepository;
import com.flowsight.repository.UserRepository;
import com.flowsight.security.RateLimiter;
import com.flowsight.storage.ReceiptImageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Permanently removes an account. Every user table cascades from users; the audit log does not,
 * and receipt images and report PDFs are files, so those are handled here.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AccountDeletionService {

    private final UserRepository      users;
    private final ReceiptRepository   receipts;
    private final ReportJobRepository reports;
    private final AuditLogRepository  auditLogs;
    private final ReceiptImageService images;
    private final PasswordEncoder     passwordEncoder;
    private final RateLimiter         rateLimiter;
    private final TransactionTemplate transaction;

    public void delete(User user, String password) {
        UUID id = user.getId();
        rateLimiter.checkAccountDeletion(id);
        // 400, not 401: the session is fine, and the web app signs out on 401
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new FlowsightException("That password is not correct.", HttpStatus.BAD_REQUEST);
        }

        List<String> imageKeys = new ArrayList<>();
        List<String> pdfs = new ArrayList<>();
        transaction.executeWithoutResult(status -> {
            imageKeys.addAll(receipts.findFilesByUserId(id));
            pdfs.addAll(reports.findFilesByUserId(id));
            auditLogs.deleteAllForUser(id, user.getEmail());
            users.deleteById(id);
        });

        // files go after the commit, so a failed delete never leaves records without their files
        imageKeys.forEach(images::delete);
        for (String pdf : pdfs) {
            try {
                Files.deleteIfExists(Path.of(pdf));
            } catch (IOException e) {
                log.warn("Could not delete a report file: {}", e.getClass().getSimpleName());
            }
        }
        log.info("Deleted account {}", id);
    }
}
