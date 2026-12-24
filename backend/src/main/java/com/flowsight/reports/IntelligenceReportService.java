package com.flowsight.reports;

import com.flowsight.dto.report.GenerateReportRequest;
import com.flowsight.dto.report.ReportJobResponse;
import com.flowsight.entity.ReportJob;
import com.flowsight.entity.ReportJobStatus;
import com.flowsight.entity.User;
import com.flowsight.exception.FlowsightException;
import com.flowsight.exception.ResourceNotFoundException;
import com.flowsight.repository.ReportJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

// Report jobs: resolve the range, queue the work, report status, serve the PDF.
@Service
@RequiredArgsConstructor
@Slf4j
public class IntelligenceReportService {

    private static final Duration STALLED_AFTER = Duration.ofMinutes(15);

    private final ReportJobRepository reportJobRepository;
    private final ReportGenerator     reportGenerator;

    // Not transactional: the job must be committed before the background thread looks for it.
    public ReportJobResponse createJob(GenerateReportRequest request, User user) {
        DateRange range = resolveRange(request);
        ReportJob job = ReportJob.builder()
            .user(user)
            .periodStart(range.from)
            .periodEnd(range.to)
            .periodLabel(range.label)
            .status(ReportJobStatus.PENDING)
            .build();
        ReportJob saved = reportJobRepository.save(job);

        reportGenerator.generate(saved.getId());

        return toResponse(saved);
    }

    public ReportJobResponse getStatus(UUID jobId, UUID userId) {
        ReportJob job = reportJobRepository.findByIdAndUserId(jobId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("ReportJob", jobId));
        return toResponse(job);
    }

    public Page<ReportJobResponse> list(UUID userId, Pageable pageable) {
        return reportJobRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
            .map(this::toResponse);
    }

    // read PDF bytes; increments the download counter
    @Transactional
    public DownloadHandle download(UUID jobId, UUID userId) {
        ReportJob job = reportJobRepository.findByIdAndUserId(jobId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("ReportJob", jobId));
        if (job.getStatus() != ReportJobStatus.READY || job.getPdfPath() == null) {
            throw new FlowsightException("Report is not ready for download", HttpStatus.CONFLICT);
        }
        try {
            byte[] bytes = Files.readAllBytes(Paths.get(job.getPdfPath()));
            job.setDownloadCount(job.getDownloadCount() + 1);
            reportJobRepository.save(job);
            String filename = String.format("flowsight-report-%s-to-%s.pdf",
                job.getPeriodStart(), job.getPeriodEnd());
            return new DownloadHandle(bytes, filename);
        } catch (IOException e) {
            // the file can be gone while the row stays, e.g. a host without a persistent disk
            log.warn("Report file missing for job {}: {}", jobId, e.getMessage());
            throw new FlowsightException("This report file is no longer stored. Generate it again.", HttpStatus.GONE);
        }
    }

    @Transactional
    public void delete(UUID jobId, UUID userId) {
        ReportJob job = reportJobRepository.findByIdAndUserId(jobId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("ReportJob", jobId));
        if (job.getPdfPath() != null) {
            try { Files.deleteIfExists(Paths.get(job.getPdfPath())); }
            catch (IOException e) { log.warn("Failed to delete report file: {}", e.getMessage()); }
        }
        reportJobRepository.delete(job);
    }

    // A restart loses the background work; without this the job stays pending forever.
    @Scheduled(fixedDelayString = "PT5M")
    public void failStalled() {
        int failed = reportJobRepository.failStalled(Instant.now().minus(STALLED_AFTER), Instant.now());
        if (failed > 0) log.warn("Marked {} stalled reports as failed", failed);
    }

    private DateRange resolveRange(GenerateReportRequest request) {
        LocalDate today = LocalDate.now();
        return switch (request.getPreset()) {
            case LAST_7_DAYS   -> new DateRange(today.minusDays(6),  today, "Last 7 days");
            case LAST_30_DAYS  -> new DateRange(today.minusDays(29), today, "Last 30 days");
            case LAST_90_DAYS  -> new DateRange(today.minusDays(89), today, "Last 90 days");
            case THIS_MONTH    -> new DateRange(today.withDayOfMonth(1), today, "This month");
            case LAST_MONTH    -> {
                LocalDate lastMonthEnd = today.withDayOfMonth(1).minusDays(1);
                LocalDate lastMonthStart = lastMonthEnd.withDayOfMonth(1);
                yield new DateRange(lastMonthStart, lastMonthEnd, "Last month");
            }
            case THIS_YEAR     -> new DateRange(today.with(TemporalAdjusters.firstDayOfYear()), today, "This year");
            case CUSTOM        -> {
                if (request.getFrom() == null || request.getTo() == null) {
                    throw new FlowsightException("CUSTOM range requires both from and to dates", HttpStatus.BAD_REQUEST);
                }
                if (request.getFrom().isAfter(request.getTo())) {
                    throw new FlowsightException("from must be on or before to", HttpStatus.BAD_REQUEST);
                }
                yield new DateRange(request.getFrom(), request.getTo(),
                    request.getFrom() + " to " + request.getTo());
            }
        };
    }

    private ReportJobResponse toResponse(ReportJob job) {
        return ReportJobResponse.builder()
            .id(job.getId())
            .periodStart(job.getPeriodStart())
            .periodEnd(job.getPeriodEnd())
            .periodLabel(job.getPeriodLabel())
            .status(job.getStatus().name())
            .pdfSizeBytes(job.getPdfSizeBytes())
            .errorMessage(job.getErrorMessage())
            .downloadCount(job.getDownloadCount())
            .createdAt(job.getCreatedAt())
            .completedAt(job.getCompletedAt())
            .build();
    }

    private record DateRange(LocalDate from, LocalDate to, String label) {}

    public record DownloadHandle(byte[] bytes, String filename) {}
}
