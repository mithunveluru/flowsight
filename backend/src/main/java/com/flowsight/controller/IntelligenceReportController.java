package com.flowsight.controller;

import com.flowsight.dto.report.GenerateReportRequest;
import com.flowsight.dto.report.ReportJobResponse;
import com.flowsight.entity.User;
import com.flowsight.reports.IntelligenceReportService;
import com.flowsight.security.RateLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/intelligence-reports")
@RequiredArgsConstructor
public class IntelligenceReportController {

    private static final int REPORTS_PER_HOUR = 20;

    private final IntelligenceReportService reportService;
    private final RateLimiter rateLimiter;

    // async job; returns PENDING, client polls for READY
    @PostMapping
    public ResponseEntity<ReportJobResponse> create(
        @Valid @RequestBody GenerateReportRequest request,
        @AuthenticationPrincipal User user
    ) {
        rateLimiter.check("report:" + user.getId(), REPORTS_PER_HOUR, Duration.ofHours(1));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(reportService.createJob(request, user));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReportJobResponse> getStatus(
        @PathVariable UUID id,
        @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(reportService.getStatus(id, user.getId()));
    }

    @GetMapping
    public ResponseEntity<Page<ReportJobResponse>> list(
        @AuthenticationPrincipal User user,
        @PageableDefault(size = 25) Pageable pageable
    ) {
        return ResponseEntity.ok(reportService.list(user.getId(), pageable));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(
        @PathVariable UUID id,
        @AuthenticationPrincipal User user
    ) {
        var handle = reportService.download(id, user.getId());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(handle.filename()).build());
        headers.setContentLength(handle.bytes().length);
        return new ResponseEntity<>(handle.bytes(), headers, HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
        @PathVariable UUID id,
        @AuthenticationPrincipal User user
    ) {
        reportService.delete(id, user.getId());
        return ResponseEntity.noContent().build();
    }
}
