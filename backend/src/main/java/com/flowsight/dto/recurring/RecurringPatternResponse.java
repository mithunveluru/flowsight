package com.flowsight.dto.recurring;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class RecurringPatternResponse {
    private UUID      id;
    private String    merchant;
    private String    period;           // enum name
    private String    periodLabel;      // "Monthly", "Every 2 weeks", etc.
    private BigDecimal estimatedAmount;
    private BigDecimal annualCost;
    private BigDecimal monthlyEquivalent;
    private LocalDate lastSeenDate;
    private LocalDate nextExpectedDate;
    private int       occurrenceCount;
    private BigDecimal confidence;
    // Tier for UI badge: HIGH | MEDIUM | POSSIBLE
    private String    confidenceTier;
    // named explicitly: Jackson drops the "is" from boolean getters and the clients read it
    @Getter(onMethod_ = @JsonProperty("isCancellationCandidate"))
    private boolean   isCancellationCandidate;
    @Getter(onMethod_ = @JsonProperty("isDismissed"))
    private boolean   isDismissed;
    @Getter(onMethod_ = @JsonProperty("isUserConfirmed"))
    private boolean   isUserConfirmed;
    // Status for frontend badge: ACTIVE | DUE_SOON | OVERDUE | MISSED
    private String    status;
    private int       daysUntilNext;    // negative when overdue
    // MODEL when the recurring-scorer detected it, RULES otherwise; the fields below are null for RULES
    private String    scoredBy;
    private BigDecimal probability;
    private LocalDate nextExpectedLow;
    private LocalDate nextExpectedHigh;
    private String    modelVersion;
    // 2 when one service is billed twice per period; estimatedAmount covers every charge
    private int       chargesPerPeriod;
}
