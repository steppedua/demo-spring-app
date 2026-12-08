package org.example.demospringapp.dto;

import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.FinancialProfile;
import org.example.demospringapp.model.RiskLevel;
import org.example.demospringapp.model.RiskReason;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AssessmentDto(
        UUID requestId, UUID customerId, BigDecimal proposedMonthlyPayment,
        AssessmentStatus status, RiskLevel riskLevel, BigDecimal debtBurdenPercent,
        String policyVersion, Instant assessedAt, FinancialProfile snapshot, CreditHistoryDto creditHistory, List<RiskReason> reasons
) {
    public AssessmentDto {
        reasons = List.copyOf(reasons);
    }
}
