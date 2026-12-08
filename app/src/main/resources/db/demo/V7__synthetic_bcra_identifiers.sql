-- Synthetic identifiers for the local BCRA HTTP fixtures.
update customer set bcra_id = '12345678910' where id = 'c51ec9a6-7055-4e8d-90f3-bec3557b80e2';
update customer set bcra_id = '12345678911' where id = '11111111-1111-4111-8111-111111111111';
update customer set bcra_id = '12345678912' where id = '22222222-2222-4222-8222-222222222222';

insert into customer (id, display_name, monthly_income, current_monthly_payments, max_overdue_days, bcra_id)
values ('33333333-3333-4333-8333-333333333333', 'Демо-клиент Г', 100000.00, 10000.00, 0, '12345678913');
