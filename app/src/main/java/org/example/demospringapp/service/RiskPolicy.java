package org.example.demospringapp.service;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.example.demospringapp.dto.CreditHistoryDto;
import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.FinancialProfile;
import org.example.demospringapp.model.RiskDecision;
import org.example.demospringapp.model.RiskLevel;
import org.example.demospringapp.model.RiskReason;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@UtilityClass
public class RiskPolicy {
    public static final String VERSION = "v2";

    private static final BigDecimal MEDIUM_SHARE = new BigDecimal("0.35");
    private static final BigDecimal HIGH_SHARE = new BigDecimal("0.55");

    public static RiskDecision evaluate(FinancialProfile profile, BigDecimal proposedPayment, CreditHistoryDto history) {
        var missing = new ArrayList<RiskReason>();
        if (profile.monthlyIncome() == null || profile.monthlyIncome().signum() == 0) {
            missing.add(new RiskReason("INCOME_UNAVAILABLE", "Для расчёта требуется положительный доход."));
        }
        if (profile.currentMonthlyPayments() == null) {
            missing.add(new RiskReason("PAYMENTS_UNKNOWN", "Нет сведений о текущих платежах."));
        }
        if (profile.maxOverdueDays() == null) {
            missing.add(new RiskReason("HISTORY_UNKNOWN", "Нет сведений о просрочке за 12 месяцев."));
        }
        if (history == null) {
            missing.add(new RiskReason("BCRA_ID_MISSING", "В профиле отсутствует идентификатор для запроса BCRA."));
        } else if (history.category() == null) {
            missing.add(new RiskReason("BCRA_HISTORY_UNAVAILABLE", "Нет подтверждённой категории BCRA за 12 месяцев."));
        }
        if (!missing.isEmpty()) {
            return new RiskDecision(AssessmentStatus.INSUFFICIENT_DATA, null, null, missing);
        }

        BigDecimal payments = profile.currentMonthlyPayments().add(proposedPayment);
        BigDecimal income = profile.monthlyIncome();
        BigDecimal mediumThreshold = income.multiply(MEDIUM_SHARE);
        BigDecimal highThreshold = income.multiply(HIGH_SHARE);
        RiskLevel burden = burdenLevel(payments, mediumThreshold, highThreshold);
        int days = profile.maxOverdueDays();
        RiskLevel overdue = overdueLevel(days);
        BigDecimal percent = payments.movePointRight(2).divide(income, 2, RoundingMode.HALF_UP);
        RiskLevel external = switch (history.category()) {
            case 1, 2 -> RiskLevel.LOW;
            case 3 -> RiskLevel.MEDIUM;
            case 4, 5 -> RiskLevel.HIGH;
            default -> throw new IllegalArgumentException("Unexpected BCRA category");
        };
        RiskLevel overall = Collections.max(List.of(burden, overdue, external));
        log.debug("Risk factor levels debtBurden={} overdue={} creditHistory={} overall={}",
                burden, overdue, external, overall);
        return new RiskDecision(AssessmentStatus.ASSESSED, overall, percent, List.of(
                new RiskReason("DEBT_BURDEN_" + burden,
                        explainBurden(burden, payments, mediumThreshold, highThreshold)),
                new RiskReason("OVERDUE_" + overdue,
                        "Максимальная просрочка за последние 12 месяцев — " + days + " дн."),
                new RiskReason("BCRA_CATEGORY_" + history.category(),
                        "Худшая подтверждённая категория BCRA за 12 месяцев — " + history.category()
                                + " за " + history.period() + ". Уровень по фактору — " + external + ".")));
    }

    private static RiskLevel burdenLevel(BigDecimal payments, BigDecimal mediumThreshold, BigDecimal highThreshold) {
        if (payments.compareTo(highThreshold) >= 0) {
            return RiskLevel.HIGH;
        }
        if (payments.compareTo(mediumThreshold) >= 0) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private static String explainBurden(RiskLevel level, BigDecimal payments,
                                        BigDecimal mediumThreshold, BigDecimal highThreshold) {
        String comparison = switch (level) {
            case LOW -> "ниже порога MEDIUM (" + rubles(mediumThreshold) + ")";
            case MEDIUM -> "в диапазоне от " + rubles(mediumThreshold) + " включительно до "
                    + rubles(highThreshold) + " исключительно";
            case HIGH -> "на уровне порога HIGH (" + rubles(highThreshold) + ") или выше";
        };
        return "Суммарные платежи " + rubles(payments) + " — " + comparison + ".";
    }

    private static String rubles(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString().replace('.', ',') + " ₽";
    }

    private static RiskLevel overdueLevel(int days) {
        if (days >= 30) {
            return RiskLevel.HIGH;
        }
        if (days > 0) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }
}
