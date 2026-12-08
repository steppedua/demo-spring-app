package org.example.demospringapp.service;

import org.example.demospringapp.dto.CreditHistoryDto;
import org.example.demospringapp.model.FinancialProfile;
import org.example.demospringapp.model.RiskReason;
import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.RiskLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RiskPolicyTest {
    private static final CreditHistoryDto NORMAL = new CreditHistoryDto("test", 1, "2026-01", "Banco Demo");

    @ParameterizedTest
    @CsvSource({"1,LOW", "2,LOW", "3,MEDIUM", "4,HIGH", "5,HIGH"})
    void combinesConfirmedBcraCategoryWithLocalFactors(int category, RiskLevel expected) {
        var history = new CreditHistoryDto("test", category, "2026-01", "Banco Demo");
        var profile = new FinancialProfile(BigDecimal.valueOf(1000), BigDecimal.ZERO, 0);
        var decision = RiskPolicy.evaluate(profile, BigDecimal.TEN, history);
        assertThat(decision.level()).isEqualTo(expected);
        assertThat(decision.reasons().getLast().code()).isEqualTo("BCRA_CATEGORY_" + category);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "14999.99 | LOW    | 34999,99 ₽ — ниже порога MEDIUM (35000 ₽)",
            "15000    | MEDIUM | 35000 ₽ — в диапазоне от 35000 ₽ включительно до 55000 ₽ исключительно",
            "34999.99 | MEDIUM | 54999,99 ₽ — в диапазоне от 35000 ₽ включительно до 55000 ₽ исключительно",
            "35000    | HIGH   | 55000 ₽ — на уровне порога HIGH (55000 ₽) или выше"})
    void comparesExactPaymentsBeforeRounding(String proposed, RiskLevel expected, String comparison) {
        var profile = new FinancialProfile(new BigDecimal("100000"), new BigDecimal("20000"), 0);
        var decision = RiskPolicy.evaluate(profile, new BigDecimal(proposed), NORMAL);

        assertThat(decision.level()).isEqualTo(expected);
        assertThat(decision.reasons()).extracting(RiskReason::code)
                .containsExactly("DEBT_BURDEN_" + expected, "OVERDUE_LOW", "BCRA_CATEGORY_1");
        assertThat(decision.reasons().getFirst().explanation()).contains(comparison);
    }

    @Test
    void explainsThresholdsEvenWhenTheyFallBetweenKopecks() {
        var profile = new FinancialProfile(new BigDecimal("100.01"), BigDecimal.ZERO, 0);
        var decision = RiskPolicy.evaluate(profile, new BigDecimal("35.00"), NORMAL);

        assertThat(decision.level()).isEqualTo(RiskLevel.LOW);
        assertThat(decision.debtBurdenPercent()).isEqualByComparingTo("35.00");
        assertThat(decision.reasons().getFirst().explanation()).contains("35 ₽ — ниже порога MEDIUM (35,0035 ₽)");
    }

    @ParameterizedTest
    @CsvSource({"0, LOW", "1, MEDIUM", "29, MEDIUM", "30, HIGH"})
    void retainsTheHigherRiskWhenPaymentHistoryIsWorse(int days, RiskLevel expected) {
        var profile = new FinancialProfile(new BigDecimal("80000"), BigDecimal.ZERO, days);
        var decision = RiskPolicy.evaluate(profile, new BigDecimal("8000"), NORMAL);

        assertThat(decision.level()).isEqualTo(expected);
        assertThat(decision.debtBurdenPercent()).isEqualByComparingTo("10.00");
    }

    @Test
    void explainsEveryMissingFactor() {
        var decision = RiskPolicy.evaluate(new FinancialProfile(null, null, null), BigDecimal.TEN, null);
        assertThat(decision.status()).isEqualTo(AssessmentStatus.INSUFFICIENT_DATA);
        assertThat(decision.level()).isNull();
        assertThat(decision.reasons()).extracting(RiskReason::code)
                .containsExactly("INCOME_UNAVAILABLE", "PAYMENTS_UNKNOWN", "HISTORY_UNKNOWN", "BCRA_ID_MISSING");
    }

    @Test
    void requiresExternalHistoryEvenWithCompleteLocalData() {
        var profile = new FinancialProfile(BigDecimal.valueOf(100000), BigDecimal.ZERO, 0);
        var decision = RiskPolicy.evaluate(profile, BigDecimal.TEN, new CreditHistoryDto("test", null, null, null));
        assertThat(decision.status()).isEqualTo(AssessmentStatus.INSUFFICIENT_DATA);
        assertThat(decision.level()).isNull();
        assertThat(decision.reasons()).extracting(RiskReason::code).containsExactly("BCRA_HISTORY_UNAVAILABLE");
    }

    @Test
    void treatsZeroIncomeAsInsufficientData() {
        var decision = RiskPolicy.evaluate(new FinancialProfile(BigDecimal.ZERO, BigDecimal.TEN, 30), BigDecimal.ONE, NORMAL);
        assertThat(decision.status()).isEqualTo(AssessmentStatus.INSUFFICIENT_DATA);
        assertThat(decision.debtBurdenPercent()).isNull();
    }
}
