create table customer (
    id uuid primary key,
    display_name varchar(120) not null,
    monthly_income numeric(14,2) check (monthly_income >= 0),
    current_monthly_payments numeric(14,2) check (current_monthly_payments >= 0),
    max_overdue_days integer check (max_overdue_days between 0 and 366)
);

create table assessment (
    request_id uuid primary key,
    customer_id uuid not null,
    proposed_monthly_payment numeric(14,2) not null check (proposed_monthly_payment > 0),
    monthly_income numeric(14,2),
    current_monthly_payments numeric(14,2),
    max_overdue_days integer,
    debt_burden_percent numeric(20,2),
    status varchar(32) not null,
    risk_level varchar(16),
    policy_version varchar(16) not null,
    assessed_at timestamptz not null,
    check (
        (status = 'ASSESSED' and risk_level is not null and risk_level in ('LOW', 'MEDIUM', 'HIGH')
            and debt_burden_percent is not null)
        or (status in ('INSUFFICIENT_DATA', 'CUSTOMER_NOT_FOUND') and risk_level is null
            and debt_burden_percent is null)
    )
);

create index assessment_customer_latest on assessment (customer_id, assessed_at desc, request_id desc);

create table assessment_reason (
    request_id uuid not null references assessment(request_id),
    position integer not null,
    code varchar(64) not null,
    explanation varchar(255) not null,
    primary key (request_id, position)
);
