package com.flowsight.reports;

import com.flowsight.dto.report.GenerateReportRequest;
import com.flowsight.entity.ReportJob;
import com.flowsight.entity.ReportJobStatus;
import com.flowsight.entity.Role;
import com.flowsight.entity.User;
import com.flowsight.repository.ReportJobRepository;
import com.flowsight.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@ActiveProfiles("test")
class ReportJobIntegrationTest {

    @Autowired private IntelligenceReportService reports;
    @Autowired private ReportJobRepository       jobs;
    @Autowired private UserRepository            users;
    @Autowired private JdbcTemplate              jdbc;
    @MockitoSpyBean private ReportAnalyticsAggregator aggregator;

    private User user;

    @BeforeEach
    void setUp() {
        user = users.save(User.builder()
            .email("report-" + UUID.randomUUID() + "@example.com").passwordHash("x").role(Role.USER).build());
    }

    @AfterEach
    void tearDown() {
        jobs.findAll().stream().filter(j -> j.getUser().getId().equals(user.getId()))
            .forEach(j -> reports.delete(j.getId(), user.getId()));
        users.deleteById(user.getId());
    }

    private UUID request() {
        GenerateReportRequest request = new GenerateReportRequest();
        request.setPreset(GenerateReportRequest.Preset.LAST_30_DAYS);
        return reports.createJob(request, user).getId();
    }

    private ReportJob await(UUID id, ReportJobStatus wanted) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        ReportJob job = jobs.findById(id).orElseThrow();
        while (job.getStatus() != wanted && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
            job = jobs.findById(id).orElseThrow();
        }
        assertThat(job.getStatus()).isEqualTo(wanted);
        return job;
    }

    @Test
    void requestReturnsBeforeTheReportIsBuilt() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> {
            release.await();
            return call.callRealMethod();
        }).when(aggregator).aggregate(any(), any(), any());

        UUID id = request();
        assertThat(reports.getStatus(id, user.getId()).getStatus()).isIn("PENDING", "GENERATING");
        release.countDown();

        assertThat(await(id, ReportJobStatus.READY).getPdfSizeBytes()).isPositive();
        assertThat(new String(reports.download(id, user.getId()).bytes(), 0, 4)).isEqualTo("%PDF");
    }

    @Test
    void failureIsRecordedOnTheJob() throws Exception {
        doThrow(new IllegalStateException("boom")).when(aggregator).aggregate(any(), any(), any());
        assertThat(await(request(), ReportJobStatus.FAILED).getErrorMessage()).doesNotContain("boom");
    }

    @Test
    void jobLostInARestartIsFailedLater() {
        ReportJob job = jobs.save(ReportJob.builder().user(user).periodStart(LocalDate.now()).periodEnd(LocalDate.now())
            .periodLabel("x").status(ReportJobStatus.GENERATING).build());
        reports.failStalled();
        assertThat(jobs.findById(job.getId()).orElseThrow().getStatus()).isEqualTo(ReportJobStatus.GENERATING);

        jdbc.update("UPDATE report_jobs SET created_at = now() - interval '1 hour' WHERE id = ?", job.getId());
        reports.failStalled();
        assertThat(jobs.findById(job.getId()).orElseThrow().getStatus()).isEqualTo(ReportJobStatus.FAILED);
    }
}
