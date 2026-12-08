alter table assessment add constraint assessment_complete_assessed_snapshot check (
    status <> 'ASSESSED' or (
        monthly_income is not null and monthly_income > 0
        and current_monthly_payments is not null
        and max_overdue_days is not null
    )
);
