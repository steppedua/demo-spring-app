package org.example.demospringapp.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.RiskLevel;
import org.example.demospringapp.model.RiskReason;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "assessment")
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class AssessmentEntity {
    @Id
    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "proposed_monthly_payment", nullable = false, precision = 14, scale = 2)
    private BigDecimal proposedMonthlyPayment;

    @Column(name = "monthly_income", precision = 14, scale = 2)
    private BigDecimal monthlyIncome;

    @Column(name = "current_monthly_payments", precision = 14, scale = 2)
    private BigDecimal currentMonthlyPayments;

    @Column(name = "max_overdue_days")
    private Integer maxOverdueDays;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AssessmentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 16)
    private RiskLevel riskLevel;

    @Column(name = "debt_burden_percent", precision = 20, scale = 2)
    private BigDecimal debtBurdenPercent;

    @Column(name = "history_source", columnDefinition = "text")
    private String historySource;

    @Column(name = "history_category")
    private Integer historyCategory;

    @Column(name = "history_period", length = 7)
    private String historyPeriod;

    @Column(name = "history_creditor", columnDefinition = "text")
    private String historyCreditor;

    @Column(name = "policy_version", nullable = false, length = 16)
    private String policyVersion;

    @Column(name = "assessed_at", nullable = false)
    private Instant assessedAt;

    @OneToMany(mappedBy = "assessment", cascade = {CascadeType.PERSIST, CascadeType.MERGE, CascadeType.REMOVE})
    @OrderBy("position ASC")
    @Builder.Default
    private List<AssessmentReasonEntity> reasons = new ArrayList<>();

    public void addReason(RiskReason reason) {
        reasons.add(AssessmentReasonEntity.builder()
                .assessment(this)
                .position(reasons.size())
                .code(reason.code())
                .explanation(reason.explanation())
                .build());
    }

    public List<AssessmentReasonEntity> getReasons() {
        return Collections.unmodifiableList(reasons);
    }
}
