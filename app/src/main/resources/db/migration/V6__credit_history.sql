alter table customer add column bcra_id varchar(11) check (bcra_id ~ '^[0-9]{11}$');

alter table assessment
    add column history_source text,
    add column history_category integer check (history_category between 1 and 5),
    add column history_period varchar(7) check (history_period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    add column history_creditor text,
    add constraint assessment_history_evidence check (
        (history_category is null and history_period is null and history_creditor is null)
        or (history_category is not null and history_period is not null and history_creditor is not null
            and history_source is not null)
    ),
    add constraint assessment_v2_history check (
        (policy_version <> 'v2' or status <> 'ASSESSED' or history_category is not null)
        and (status <> 'CUSTOMER_NOT_FOUND' or history_source is null)
    );
