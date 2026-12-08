package org.example.demospringapp.dto;

import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.util.UUID;

public record ScoringRequest(
        @JsonDeserialize(converter = UuidTextConverter.class) UUID requestId,
        @JsonDeserialize(converter = UuidTextConverter.class) UUID customerId,
        BigDecimal proposedMonthlyPayment
) {
    public ScoringRequest {
        if (requestId == null || customerId == null) {
            throw new IllegalArgumentException("Для расчёта требуются requestId и customerId.");
        }
        if (proposedMonthlyPayment == null || proposedMonthlyPayment.signum() <= 0
                || proposedMonthlyPayment.scale() > 2
                || (long) proposedMonthlyPayment.precision() - proposedMonthlyPayment.scale() > 12) {
            throw new IllegalArgumentException("Платёж должен быть положительным, до 12 цифр до запятой и 2 после.");
        }
    }
}
