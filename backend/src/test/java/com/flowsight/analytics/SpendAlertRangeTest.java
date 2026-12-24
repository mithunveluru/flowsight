package com.flowsight.analytics;

import com.flowsight.dto.analytics.SpendAlert;
import com.flowsight.entity.TransactionCategory;
import com.flowsight.entity.TransactionType;
import com.flowsight.ml.forecast.ForecastService;
import com.flowsight.repository.TransactionRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Alerts compare a range with the same number of average months.
class SpendAlertRangeTest {

    private static final UUID USER = UUID.randomUUID();
    private final LocalDate today = LocalDate.now();

    // spend in the selected range, spend in the window before it, and when the user's data starts
    private List<SpendAlert> alerts(LocalDate from, String inRange, String before, LocalDate firstActivity) {
        TransactionRepository repo = mock(TransactionRepository.class);
        when(repo.topMerchantsRaw(any(), any(), any(), any())).thenReturn(List.of());
        when(repo.findEarliestTransactionDate(USER)).thenReturn(Optional.of(firstActivity));
        when(repo.categoryBreakdown(eq(USER), eq(TransactionType.DEBIT), any(), any())).thenAnswer(call -> {
            boolean selected = call.getArgument(2).equals(from);
            return List.<Object[]>of(new Object[] {TransactionCategory.GROCERIES, new BigDecimal(selected ? inRange : before), 1L});
        });
        return new AnalyticsService(repo, mock(ForecastService.class)).getOverview(USER, from, today).getAlerts();
    }

    @Test
    void steadySpendingOverSixMonths_raisesNothing() {
        LocalDate from = today.minusMonths(6).withDayOfMonth(1);
        assertThat(alerts(from, "28000", "12000", from.minusYears(1))).isEmpty();
    }

    @Test
    void realIncreaseOverSixMonths_isReported() {
        LocalDate from = today.minusMonths(6).withDayOfMonth(1);
        assertThat(alerts(from, "60000", "12000", from.minusYears(1))).hasSize(1);
    }

    @Test
    void oneMonthOfHistory_isNotDividedByThree() {
        LocalDate from = today.withDayOfMonth(1);
        assertThat(alerts(from, "4000", "4000", from.minusMonths(1))).isEmpty();
    }
}
