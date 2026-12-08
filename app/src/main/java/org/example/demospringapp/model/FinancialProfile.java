package org.example.demospringapp.model;

import java.math.BigDecimal;

public record FinancialProfile(
        BigDecimal monthlyIncome,
        BigDecimal currentMonthlyPayments,
        Integer maxOverdueDays
) {}
