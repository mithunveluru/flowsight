package com.flowsight.reports;

import com.flowsight.entity.ReportJob;
import com.flowsight.entity.ReportJobStatus;
import com.flowsight.repository.ReportJobRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.UUID;

// Builds report PDFs in the background. A bean of its own because @Async is ignored on a call from
// within the same class. No transaction around the work: it can wait on an LLM and must not hold a connection.
@Component
@RequiredArgsConstructor
@Slf4j
public class ReportGenerator {

    @Value("${application.storage.upload-dir:/tmp/flowsight-receipts}")
    private String uploadDirRoot;

    private Path reportsRoot;

    private final ReportJobRepository       reportJobRepository;
    private final ReportAnalyticsAggregator analyticsAggregator;
    private final ReportInsightGenerator    insightGenerator;
    private final PdfGenerationService      pdfGenerationService;

    @PostConstruct
    void init() {
        reportsRoot = Paths.get(uploadDirRoot, "..", "flowsight-reports").toAbsolutePath().normalize();
        try {
            Files.createDirectories(reportsRoot);
            log.info("Intelligence-report storage initialized at: {}", reportsRoot);
        } catch (IOException e) {
            log.warn("Could not create reports directory {}: {}", reportsRoot, e.getMessage());
        }
    }

    @Async
    public void generate(UUID jobId) {
        try {
            build(jobId);
        } catch (Exception e) {
            log.warn("Report generation failed for job {}: {}", jobId, e.getMessage(), e);
            reportJobRepository.findById(jobId).ifPresent(job -> {
                job.setStatus(ReportJobStatus.FAILED);
                job.setErrorMessage("The report could not be generated. Try again.");
                job.setCompletedAt(Instant.now());
                reportJobRepository.save(job);
            });
        }
    }

    private void build(UUID jobId) throws IOException {
        ReportJob job = reportJobRepository.findById(jobId).orElse(null);
        if (job == null) return; // deleted while it waited
        job.setStatus(ReportJobStatus.GENERATING);
        job = reportJobRepository.save(job);

        UUID userId = job.getUser().getId();
        ReportData data = analyticsAggregator.aggregate(userId, job.getPeriodStart(), job.getPeriodEnd());
        byte[] pdf = pdfGenerationService.generate(data, insightGenerator.generate(data));

        Path userDir = reportsRoot.resolve(userId.toString());
        Files.createDirectories(userDir);
        Path pdfPath = userDir.resolve(jobId + ".pdf");
        Files.write(pdfPath, pdf);

        // the report or the whole account may have been deleted meanwhile; leave no file behind
        if (reportJobRepository.markReady(jobId, pdfPath.toString(), (long) pdf.length, Instant.now()) == 0) {
            Files.deleteIfExists(pdfPath);
            return;
        }
        log.info("Generated intelligence report {} ({} bytes) for user {}", jobId, pdf.length, userId);
    }
}
