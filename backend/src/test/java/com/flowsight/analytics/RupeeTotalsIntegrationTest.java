package com.flowsight.analytics;

import com.flowsight.analytics.simulation.BaselineCalculator;
import com.flowsight.dto.budget.BudgetRequest;
import com.flowsight.dto.transaction.CreateTransactionRequest;
import com.flowsight.entity.Role;
import com.flowsight.entity.TransactionCategory;
import com.flowsight.entity.TransactionType;
import com.flowsight.entity.User;
import com.flowsight.ml.forecast.ForecastService;
import com.flowsight.repository.UserRepository;
import com.flowsight.service.BudgetService;
import com.flowsight.service.ExportService;
import com.flowsight.service.ReportService;
import com.flowsight.service.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// There is no exchange rate, so 100 dollars must never be added up as 100 rupees.
@SpringBootTest
@ActiveProfiles("test")
class RupeeTotalsIntegrationTest {

    private static final LocalDate TODAY = LocalDate.now();
    private static final LocalDate FROM  = TODAY.minusDays(100);

    @Autowired private TransactionService        transactions;
    @Autowired private AnalyticsService          analytics;
    @Autowired private BehavioralAnalysisService habits;
    @Autowired private RecurringDetectionService recurring;
    @Autowired private LeakDetectionService      leaks;
    @Autowired private BaselineCalculator        baseline;
    @Autowired private ForecastService           forecast;
    @Autowired private BudgetService             budgets;
    @Autowired private ReportService             reports;
    @Autowired private ExportService             export;
    @Autowired private UserRepository            users;
    @Autowired private JdbcTemplate              jdbc;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = users.save(User.builder()
            .email("rupees-" + UUID.randomUUID() + "@example.com").passwordHash("x").role(Role.USER).build()).getId();
        for (int day : new int[]{0, 30, 60, 90}) {
            add("INR", "499", day, "Netflix", TransactionType.DEBIT, TransactionCategory.SUBSCRIPTIONS);
            add("INR", "2000", day, "Grocery Mart", TransactionType.DEBIT, TransactionCategory.FOOD_DINING);
            add("INR", "5000", day, "PPF deposit", TransactionType.DEBIT, null);
            add("INR", "90000", day, "Employer", TransactionType.CREDIT, null);
        }
        BudgetRequest budget = new BudgetRequest();
        budget.setCategory(TransactionCategory.FOOD_DINING);
        budget.setMonthlyLimit(new BigDecimal("8000"));
        budgets.create(budget, userId);
    }

    @AfterEach
    void tearDown() {
        for (String table : List.of("transactions", "recurring_patterns", "budgets")) {
            jdbc.update("DELETE FROM " + table + " WHERE user_id = ?", userId);
        }
        users.deleteById(userId);
    }

    @Test
    void otherCurrencies_changeNoFigureAndAreCountedAsLeftOut() {
        Map<String, Object> rupeesOnly = figures();
        assertThat(rupeesOnly.get("spend").toString()).startsWith("29996");
        assertThat(rupeesOnly.get("recurring").toString()).contains("Netflix");
        assertThat(analytics.getOverview(userId, FROM, TODAY).getOtherCurrencyCount()).isZero();

        for (int day : new int[]{0, 30, 60, 90}) {
            add("USD", "300", day, "Grocery Mart", TransactionType.DEBIT, TransactionCategory.FOOD_DINING);
            add("USD", "12", day, "Dropbox", TransactionType.DEBIT, TransactionCategory.SUBSCRIPTIONS);
            add("USD", "700", day, "PPF deposit", TransactionType.DEBIT, null);
            add("USD", "4000", day, "Employer", TransactionType.CREDIT, null);
        }

        assertThat(figures()).isEqualTo(rupeesOnly);
        assertThat(analytics.getOverview(userId, FROM, TODAY).getOtherCurrencyCount()).isEqualTo(16);
        assertThat(reports.buildMonthlyReport(userId, FROM, TODAY).getOtherCurrencyCount()).isEqualTo(16);
        assertThat(export.exportTransactionsCsv(userId, FROM, TODAY, null).lines().filter(l -> l.contains(",USD,")))
            .hasSize(16);
    }

    private Map<String, Object> figures() {
        var overview = analytics.getOverview(userId, FROM, TODAY);
        var history  = forecast.history(userId, TODAY);
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("spend", overview.getTotalSpend());
        f.put("income", overview.getTotalIncome());
        f.put("count", overview.getTransactionCount());
        f.put("categories", overview.getCategoryBreakdown());
        f.put("merchants", overview.getTopMerchants());
        f.put("alerts", overview.getAlerts());
        f.put("trend", analytics.getTrend(userId, 6).getPoints().toString());
        f.put("history", Arrays.toString(history.net()));
        f.put("habits", habits.analyze(userId).toString());
        f.put("tax", reports.buildMonthlyReport(userId, FROM, TODAY).getTaxSummary().toString());
        f.put("recurring", recurring.detectAndRefresh(userId).stream()
            .map(p -> p.getMerchant() + " " + p.getEstimatedAmount() + " " + p.getOccurrenceCount()).sorted().toList());
        f.put("leaks", leaks.detectLeaks(userId).toString());
        f.put("baseline", baseline.compute(userId).toString());
        f.put("budgets", budgets.list(userId).stream().map(b -> b.getCurrentSpend()).toList());
        return f;
    }

    private void add(String currency, String amount, int daysAgo, String merchant,
                     TransactionType type, TransactionCategory category) {
        CreateTransactionRequest r = new CreateTransactionRequest();
        r.setCurrency(currency);
        r.setAmount(new BigDecimal(amount));
        r.setTransactionDate(TODAY.minusDays(daysAgo));
        r.setDescription(merchant);
        r.setMerchant(merchant);
        r.setType(type);
        r.setCategory(category);
        transactions.create(r, userId);
    }
}
