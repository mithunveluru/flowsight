package com.flowsight.service;

import com.flowsight.analytics.RecurringDetectionService;
import com.flowsight.dto.goal.GoalContributionRequest;
import com.flowsight.dto.goal.GoalRequest;
import com.flowsight.dto.transaction.BulkImportResult;
import com.flowsight.dto.transaction.CreateTransactionRequest;
import com.flowsight.entity.Receipt;
import com.flowsight.entity.ReceiptStatus;
import com.flowsight.entity.Role;
import com.flowsight.entity.TransactionType;
import com.flowsight.entity.User;
import com.flowsight.exception.FlowsightException;
import com.flowsight.exception.GlobalExceptionHandler;
import com.flowsight.exception.QuotaExceededException;
import com.flowsight.repository.ReceiptRepository;
import com.flowsight.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchException;

// What the database has to hold when requests repeat or overlap.
@SpringBootTest
@ActiveProfiles("test")
class MoneyIntegrityIntegrationTest {

    private static final String STATEMENT = """
        Date,Description,Amount,Type
        2026-01-04,Grocery Mart,500,DEBIT
        2026-01-05,Corner Cafe,120,DEBIT
        2026-01-05,Corner Cafe,120,DEBIT
        """;

    @Autowired private TransactionService        transactions;
    @Autowired private GoalService               goals;
    @Autowired private ReceiptQuotaService       quota;
    @Autowired private ReceiptService            receipts;
    @Autowired private RecurringDetectionService recurring;
    @Autowired private ReceiptRepository         receiptRows;
    @Autowired private UserRepository            users;
    @Autowired private JdbcTemplate              jdbc;

    private User user;

    @BeforeEach
    void setUp() {
        user = users.save(User.builder()
            .email("money-" + UUID.randomUUID() + "@example.com").passwordHash("x").role(Role.USER).build());
    }

    @AfterEach
    void tearDown() {
        for (String table : List.of("transactions", "receipts", "recurring_patterns", "financial_goals")) {
            jdbc.update("DELETE FROM " + table + " WHERE user_id = ?", user.getId());
        }
        users.deleteById(user.getId());
    }

    private BulkImportResult importCsv(String csv) throws Exception {
        return transactions.importCsv(
            new MockMultipartFile("file", "s.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), user.getId());
    }

    private BigDecimal total() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE user_id = ?",
            BigDecimal.class, user.getId());
    }

    private <T> List<Future<T>> together(int callers, Callable<T> work) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> results = new ArrayList<>();
        for (int i = 0; i < callers; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return work.call();
            }));
        }
        start.countDown();
        for (Future<T> f : results) {
            try { f.get(); } catch (ExecutionException ignored) { /* each test checks the outcome */ }
        }
        pool.shutdown();
        return results;
    }

    @Test
    void importingTheSameFileTwice_addsNothing() throws Exception {
        assertThat(importCsv(STATEMENT).getImported()).isEqualTo(3); // both coffees are real

        BulkImportResult again = importCsv(STATEMENT);

        assertThat(again.getImported()).isZero();
        assertThat(again.getDuplicates()).isEqualTo(3);
        assertThat(again.getSkipped()).isZero();
        assertThat(total()).isEqualByComparingTo("740");
    }

    @Test
    void overlappingFile_addsOnlyTheNewRows() throws Exception {
        importCsv(STATEMENT);
        BulkImportResult next = importCsv(STATEMENT + "2026-01-05,Corner Cafe,120,DEBIT\n2026-01-06,Fuel,900,DEBIT\n");
        assertThat(next.getImported()).isEqualTo(2);
        assertThat(next.getDuplicates()).isEqualTo(3);
        assertThat(total()).isEqualByComparingTo("1760");
    }

    @Test
    void retriedUploadRunningAtTheSameTime_importsOnce() throws Exception {
        together(3, () -> importCsv(STATEMENT));
        assertThat(total()).isEqualByComparingTo("740");
    }

    @Test
    void longNarration_isStored() throws Exception {
        String narration = "Zq ".repeat(150).trim();
        CreateTransactionRequest manual = new CreateTransactionRequest();
        manual.setAmount(BigDecimal.TEN);
        manual.setType(TransactionType.DEBIT);
        manual.setDescription(narration);
        manual.setTransactionDate(LocalDate.of(2026, 1, 4));

        assertThat(transactions.create(manual, user.getId()).getMerchant()).hasSizeLessThanOrEqualTo(255);
        assertThat(importCsv("Date,Description,Amount\n2026-01-05," + narration + ",-5\n").getImported()).isEqualTo(1);
    }

    @Test
    void sortingByAnUnknownField_isABadRequest() {
        Exception thrown = catchException(() -> transactions.list(user.getId(), null, null, null,
            PageRequest.of(0, 5, Sort.by("nope"))));
        assertThat(new GlobalExceptionHandler().handleGeneric(thrown).getStatusCode().value()).isEqualTo(400);
    }

    private GoalRequest goal(LocalDate targetDate) {
        GoalRequest request = new GoalRequest();
        request.setName("Trip");
        request.setTargetAmount(new BigDecimal("10000"));
        request.setTargetDate(targetDate);
        return request;
    }

    @Test
    void contributionsMadeTogether_allCount() throws Exception {
        UUID id = goals.create(goal(LocalDate.now().plusYears(1)), user.getId()).getId();
        GoalContributionRequest hundred = new GoalContributionRequest();
        hundred.setAmount(new BigDecimal("100"));

        together(8, () -> goals.contribute(id, hundred, user.getId()));

        assertThat(goals.getById(id, user.getId()).getCurrentAmount()).isEqualByComparingTo("800");
    }

    @Test
    void overdueGoal_canBeRenamedButNotMovedToAnotherPastDate() {
        assertThatThrownBy(() -> goals.create(goal(LocalDate.now()), user.getId())).isInstanceOf(FlowsightException.class);
        UUID id = goals.create(goal(LocalDate.now().plusDays(5)), user.getId()).getId();
        LocalDate overdue = LocalDate.now().minusDays(3);
        jdbc.update("UPDATE financial_goals SET target_date = ? WHERE id = ?", overdue, id);

        GoalRequest renamed = goal(overdue);
        renamed.setName("Later trip");
        assertThat(goals.update(id, renamed, user.getId()).getName()).isEqualTo("Later trip");
        assertThatThrownBy(() -> goals.update(id, goal(overdue.minusDays(1)), user.getId()))
            .isInstanceOf(FlowsightException.class);
    }

    @Test
    void parallelUploads_cannotPassTheQuota() throws Exception {
        jdbc.update("UPDATE users SET receipt_limit = 2 WHERE id = ?", user.getId());
        List<Future<Boolean>> results = together(6, () -> {
            quota.reserve(user);
            return true;
        });
        int taken = 0;
        for (Future<Boolean> f : results) {
            try {
                if (f.get()) taken++;
            } catch (ExecutionException e) {
                assertThat(e.getCause()).isInstanceOf(QuotaExceededException.class);
            }
        }
        assertThat(taken).isEqualTo(2);
    }

    @Test
    void rescansInTwoTabs_bothSucceed() throws Exception {
        StringBuilder csv = new StringBuilder("Date,Description,Amount,Type\n");
        for (int m = 0; m < 8; m++) {
            csv.append(LocalDate.now().minusMonths(m).minusDays(3)).append(",NETFLIX.COM,649,DEBIT\n");
        }
        importCsv(csv.toString());
        for (Future<?> f : together(4, () -> recurring.detectAndRefresh(user.getId()))) f.get();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM recurring_patterns WHERE user_id = ?",
            Integer.class, user.getId())).isEqualTo(1);
    }

    @Test
    void receiptLeftBehindByARestart_isFailedLater() {
        Receipt stuck = receiptRows.save(Receipt.builder().user(user).fileName("r.jpg").fileSize(1L)
            .mimeType("image/jpeg").status(ReceiptStatus.PROCESSING).build());
        receipts.failStalled();
        assertThat(receiptRows.findById(stuck.getId()).orElseThrow().getStatus()).isEqualTo(ReceiptStatus.PROCESSING);

        jdbc.update("UPDATE receipts SET created_at = now() - interval '1 hour' WHERE id = ?", stuck.getId());
        receipts.failStalled();
        assertThat(receiptRows.findById(stuck.getId()).orElseThrow().getStatus()).isEqualTo(ReceiptStatus.FAILED);
    }
}
