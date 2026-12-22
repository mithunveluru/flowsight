package com.flowsight.controller;

import com.flowsight.dto.account.AccountResponse;
import com.flowsight.dto.account.AuditLogResponse;
import com.flowsight.dto.account.DeleteAccountRequest;
import com.flowsight.dto.account.UpdatePreferencesRequest;
import com.flowsight.entity.User;
import com.flowsight.service.AccountDeletionService;
import com.flowsight.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;
    private final AccountDeletionService deletionService;

    @GetMapping
    public ResponseEntity<AccountResponse> getAccount(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(accountService.getAccount(user.getId()));
    }

    @PatchMapping("/preferences")
    public ResponseEntity<AccountResponse> updatePreferences(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody UpdatePreferencesRequest request
    ) {
        return ResponseEntity.ok(accountService.updatePreferences(user, request));
    }

    // POST, not DELETE: the password travels in the body, which DELETE does not reliably carry
    @PostMapping("/delete")
    public ResponseEntity<Void> deleteAccount(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody DeleteAccountRequest request
    ) {
        deletionService.delete(user, request.getPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/audit-log")
    public ResponseEntity<Page<AuditLogResponse>> getAuditLog(
        @AuthenticationPrincipal User user,
        @PageableDefault(size = 50) Pageable pageable
    ) {
        return ResponseEntity.ok(accountService.getAuditLog(user.getId(), pageable));
    }
}
