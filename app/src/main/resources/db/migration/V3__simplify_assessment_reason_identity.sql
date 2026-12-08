alter table assessment_reason add column id bigint generated always as identity;

alter table assessment_reason
    drop constraint assessment_reason_pkey,
    add constraint assessment_reason_pkey primary key (id),
    add constraint assessment_reason_request_position_key unique (request_id, position);
