-- PostgreSQL orders numeric NaN above infinity, so a lower bound alone accepts NaN.
alter table customer add constraint customer_finite_amounts
    check (monthly_income < 'Infinity'::numeric and current_monthly_payments < 'Infinity'::numeric);

alter table assessment
    add constraint assessment_valid_amounts check (
        proposed_monthly_payment < 'Infinity'::numeric
        and monthly_income >= 0 and monthly_income < 'Infinity'::numeric
        and current_monthly_payments >= 0 and current_monthly_payments < 'Infinity'::numeric
        and debt_burden_percent >= 0 and debt_burden_percent < 'Infinity'::numeric
    ),
    add constraint assessment_valid_overdue_days check (max_overdue_days between 0 and 366),
    add constraint assessment_unknown_customer_snapshot check (
        status <> 'CUSTOMER_NOT_FOUND'
        or (monthly_income is null and current_monthly_payments is null and max_overdue_days is null)
    );

alter table assessment_reason add constraint assessment_reason_nonnegative_position check (position >= 0);
