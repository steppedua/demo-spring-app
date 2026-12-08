package org.example.demospringapp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "customer")
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class CustomerEntity {
    @Id
    private UUID id;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "bcra_id", length = 11)
    private String bcraId;

    @Column(name = "monthly_income", precision = 14, scale = 2)
    private BigDecimal monthlyIncome;

    @Column(name = "current_monthly_payments", precision = 14, scale = 2)
    private BigDecimal currentMonthlyPayments;

    @Column(name = "max_overdue_days")
    private Integer maxOverdueDays;
}
