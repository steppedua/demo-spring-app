package org.example.demospringapp.model;

import java.math.BigDecimal;
import java.util.List;

public record RiskDecision(AssessmentStatus status, RiskLevel level, BigDecimal debtBurdenPercent,
                           List<RiskReason> reasons) {
    public RiskDecision {
        reasons = List.copyOf(reasons);
    }

    public static RiskDecision unknownCustomer() {
        return new RiskDecision(AssessmentStatus.CUSTOMER_NOT_FOUND, null, null, List.of(
                new RiskReason("CUSTOMER_NOT_FOUND", "На момент расчёта профиль клиента отсутствовал.")));
    }
}
