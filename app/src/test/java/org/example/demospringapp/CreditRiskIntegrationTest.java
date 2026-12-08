package org.example.demospringapp;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.Persistence;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.example.credithistory.CreditHistoryClient;
import org.example.demospringapp.dto.ScoringRequest;
import org.example.demospringapp.entity.AssessmentReasonEntity;
import org.example.demospringapp.repository.AssessmentRepository;
import org.example.demospringapp.service.AssessmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties.AckMode;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.example.demospringapp.config.KafkaConfiguration.SCORING_TOPIC_V1;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
@Testcontainers
@MockitoSpyBean(types = KafkaTemplate.class)
class CreditRiskIntegrationTest {
    private static final String DEMO_CUSTOMER = "c51ec9a6-7055-4e8d-90f3-bec3557b80e2";
    private static final Duration TIMEOUT = Duration.ofSeconds(25);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newHttpClient();

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17.12");
    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.2.2");

    @Container
    static final GenericContainer<?> bcra = new GenericContainer<>("wiremock/wiremock:3.13.1")
            .withExposedPorts(8080)
            .withCopyFileToContainer(MountableFile.forClasspathResource("bcra/mappings"), "/home/wiremock/mappings")
            .waitingFor(Wait.forHttp("/__admin/health"));

    @DynamicPropertySource
    static void connections(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("credit-history.base-url", () -> "http://" + bcra.getHost() + ":" + bcra.getMappedPort(8080));
    }

    @LocalServerPort
    int port;
    @Autowired
    KafkaTemplate<String, byte[]> producer;
    @Autowired
    KafkaListenerEndpointRegistry listeners;
    @Autowired
    JdbcTemplate db;
    @Autowired
    TransactionTemplate transactions;
    @Autowired
    AssessmentRepository assessments;
    @Autowired
    MeterRegistry metrics;
    @MockitoSpyBean
    AssessmentService service;
    @MockitoSpyBean
    CreditHistoryClient historyClient;

    @BeforeEach
    void waitForAllThreeConsumers() {
        var container = (ConcurrentMessageListenerContainer<?, ?>) listeners.getListenerContainers().iterator().next();
        await().atMost(TIMEOUT).untilAsserted(() ->
                assertThat(container.getAssignmentsByClientId().values()).hasSize(3)
                        .allSatisfy(partitions -> assertThat(partitions).hasSize(1)));
    }

    @Test
    void preservesSnapshotAcrossConcurrentDeliveriesAndProfileChanges() throws Exception {
        UUID id = UUID.randomUUID();
        UUID customer = UUID.randomUUID();
        db.update("insert into customer values (?, 'Test customer', 100000, 20000, 0, '12345678910')", customer);
        var initialProfile = JSON.readTree(get("/customers/" + customer).body());
        assertThat(initialProfile.get("customerId").asString()).isEqualTo(customer.toString());
        assertThat(initialProfile.get("latestAssessment").isNull()).isTrue();
        double duplicates = counter("credit.risk.duplicates");
        var medium = metrics.get("credit.risk.assessments").tag("outcome", "MEDIUM").counter();
        double initialMedium = medium.count();
        var duration = metrics.get("credit.risk.processing").timer();
        long initialMeasurements = duration.count();
        byte[] body = payload(id, customer.toString(), "15000.00");
        // Hold the real lock until all three deliveries are contending for it.
        transactions.executeWithoutResult(tx -> {
            assessments.lockRequest(id);
            for (int partition = 0; partition < 3; partition++) {
                send(id, body, partition);
            }
            awaitBlockedDeliveries(3);
        });
        await().atMost(TIMEOUT).until(() -> counter("credit.risk.duplicates") == duplicates + 2);

        var stored = assessment(id);
        assertThat(stored.get("riskLevel").asString()).isEqualTo("MEDIUM");
        assertThat(stored.get("debtBurdenPercent").decimalValue()).isEqualByComparingTo("35.00");
        assertThat(stored.get("policyVersion").asString()).isEqualTo("v2");
        assertThat(stored.get("snapshot").get("monthlyIncome").decimalValue()).isEqualByComparingTo("100000");
        assertThat(stored.get("reasons")).extracting(reason -> reason.get("code").asString())
                .containsExactly("DEBT_BURDEN_MEDIUM", "OVERDUE_LOW", "BCRA_CATEGORY_1");
        assertThat(db.queryForObject("select count(*) from assessment where request_id=?", Integer.class, id))
                .isOne();
        db.update("update customer set monthly_income=10000 where id=?", customer);
        long duplicateOffset = send(id, payload(id, customer.toString(), "15000"), 0);
        try (var admin = kafkaAdmin()) {
            await().atMost(TIMEOUT).untilAsserted(() ->
                    assertThat(committedOffset(admin, 0)).isEqualTo(duplicateOffset + 1));
        }
        await().atMost(TIMEOUT).until(() -> counter("credit.risk.duplicates") == duplicates + 3);
        assertThat(assessment(id)).isEqualTo(stored);
        var profile = JSON.readTree(get("/customers/" + customer).body());
        assertThat(profile.get("profile").get("monthlyIncome").decimalValue()).isEqualByComparingTo("10000");
        assertThat(profile.get("latestAssessment").asString()).isEqualTo("/api/v1/assessments/" + id);

        byte[] conflict = payload(id, customer.toString(), "14999");
        send(id, conflict, 0);
        assertDeadLetter(id, conflict, 0);
        assertThat(assessment(id)).isEqualTo(stored);
        verify(historyClient, times(1)).history("12345678910");
        assertThat(stored.get("creditHistory").get("creditor").asString()).isEqualTo("Banco Demo A");
        assertThat(medium.count()).isEqualTo(initialMedium + 1);
        assertThat(duration.count()).isEqualTo(initialMeasurements + 1);
    }

    @Test
    void distinguishesMissingDataAndUnknownCustomersFromMissingResources() throws Exception {
        UUID incomplete = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        send(incomplete, payload(incomplete, "22222222-2222-4222-8222-222222222222", "10"), 0);
        send(unknown, payload(unknown, UUID.randomUUID().toString(), "10"), 1);
        var missingData = assessment(incomplete);
        assertThat(missingData.get("status").asString()).isEqualTo("INSUFFICIENT_DATA");
        assertThat(missingData.get("riskLevel").isNull()).isTrue();
        assertThat(missingData.get("reasons")).extracting(reason -> reason.get("code").asString())
                .containsExactly("INCOME_UNAVAILABLE", "BCRA_HISTORY_UNAVAILABLE");
        var unknownCustomer = assessment(unknown);
        assertThat(unknownCustomer.get("status").asString()).isEqualTo("CUSTOMER_NOT_FOUND");
        assertThat(unknownCustomer.get("snapshot").isNull()).isTrue();
        assertThat(get("/customers/" + UUID.randomUUID()).statusCode()).isEqualTo(404);
        assertThat(get("/assessments/" + UUID.randomUUID()).statusCode()).isEqualTo(404);
        assertThat(get("/customers/invalid").statusCode()).isEqualTo(400);
        assertThat(get("/customers/1-2-3-4-5").statusCode()).isEqualTo(400);
        assertThat(get("/assessments/1-2-3-4-5").statusCode()).isEqualTo(400);
    }

    @Test
    void retainsAnEmptySnapshotWhenTheCustomerExistsWithoutFinancialData() throws Exception {
        UUID customer = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        db.update("insert into customer (id, display_name) values (?, 'Test customer')", customer);
        send(request, payload(request, customer.toString(), "10"), 0);

        var stored = assessment(request);
        assertThat(stored.get("status").asString()).isEqualTo("INSUFFICIENT_DATA");
        var snapshot = stored.get("snapshot");
        assertThat(snapshot.isObject()).isTrue();
        assertThat(snapshot.get("monthlyIncome").isNull()).isTrue();
        assertThat(snapshot.get("currentMonthlyPayments").isNull()).isTrue();
        assertThat(snapshot.get("maxOverdueDays").isNull()).isTrue();
        assertThat(JSON.readTree(get("/customers/" + customer).body()).get("profile")).isEqualTo(snapshot);
    }

    @Test
    void databaseRejectsNonFiniteIncomeBeforeItCanReachScoring() {
        assertThatThrownBy(() -> db.update("""
                insert into customer (id, display_name, monthly_income)
                values (?, 'Test customer', 'NaN')
                """, UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("customer_finite_amounts");
    }

    @Test
    void fetchesHistoricalReasonsByPositionOnlyWhenRequested() {
        UUID id = UUID.randomUUID();
        db.update("""
                insert into assessment (request_id, customer_id, proposed_monthly_payment, monthly_income,
                    current_monthly_payments, max_overdue_days, status, risk_level, debt_burden_percent,
                    policy_version, assessed_at)
                values (?, ?, 15000, 100000, 20000, 0, 'ASSESSED', 'MEDIUM', 35, 'v1', now())
                """, id, UUID.fromString(DEMO_CUSTOMER));
        // Insert in reverse order so the generated IDs have a different order than the reasons.
        db.update("""
                insert into assessment_reason (request_id, position, code, explanation)
                values (?, 1, 'OVERDUE_LOW', 'Просрочка 0 дней.'),
                       (?, 0, 'DEBT_BURDEN_MEDIUM', 'Доля платежей 35 %.')
                """, id, id);

        var original = assessment(id);
        assertThat(original.get("creditHistory").isNull()).isTrue();
        assertThat(original.get("policyVersion").asString()).isEqualTo("v1");
        assertThat(service.process(new ScoringRequest(id, UUID.fromString(DEMO_CUSTOMER),
                BigDecimal.valueOf(15000))).duplicate()).isTrue();
        verifyNoInteractions(historyClient);
        assertThat(assessment(id)).isEqualTo(original);

        var persistence = Persistence.getPersistenceUtil();
        var summary = transactions.execute(tx -> assessments.findById(id).orElseThrow());
        assertThat(persistence.isLoaded(summary, "reasons")).isFalse();

        var detailed = transactions.execute(tx -> assessments.findWithReasonsByRequestId(id).orElseThrow());
        assertThat(persistence.isLoaded(detailed, "reasons")).isTrue();
        assertThat(detailed.getReasons())
                .extracting(AssessmentReasonEntity::getCode, AssessmentReasonEntity::getExplanation)
                .containsExactly(tuple("DEBT_BURDEN_MEDIUM", "Доля платежей 35 %."),
                        tuple("OVERDUE_LOW", "Просрочка 0 дней."));
    }

    @ParameterizedTest
    @CsvSource({" , 0, 0", "0, 0, 0", "100, , 0", "100, 0, "})
    void databaseRequiresCompleteSnapshotForAssessedResults(BigDecimal income, BigDecimal payments, Integer days) {
        assertThatThrownBy(() -> db.update("""
                insert into assessment (request_id, customer_id, proposed_monthly_payment, monthly_income,
                    current_monthly_payments, max_overdue_days, status, risk_level, debt_burden_percent,
                    policy_version, assessed_at)
                values (?, ?, 10, ?, ?, ?, 'ASSESSED', 'LOW', 10, 'v1.1', now())
                """, UUID.randomUUID(), UUID.randomUUID(), income, payments, days))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("assessment_complete_assessed_snapshot");
    }

    @Test
    void rollsBackAssessmentAndReasonsTogetherAndAcceptsRedelivery() {
        UUID id = UUID.randomUUID();
        transactions.executeWithoutResult(tx -> {
            service.process(command(id));
            assertThat(assessments.findWithReasonsByRequestId(id).orElseThrow().getReasons()).hasSize(3);
            tx.setRollbackOnly();
        });

        assertThat(assessments.findById(id)).isEmpty();
        assertThat(db.queryForObject("select count(*) from assessment_reason where request_id=?", Integer.class, id))
                .isZero();
        send(id, payload(id, DEMO_CUSTOMER, "10"), 0);
        assertThat(assessment(id).get("reasons")).extracting(reason -> reason.get("code").asString())
                .containsExactly("DEBT_BURDEN_LOW", "OVERDUE_LOW", "BCRA_CATEGORY_1");
    }

    @Test
    void retriesAfterLockTimeoutAndCommitsOffsetOnlyAfterSaving() {
        var container = listeners.getListenerContainers().iterator().next();
        assertThat(container.getContainerProperties().getAckMode()).isEqualTo(AckMode.MANUAL_IMMEDIATE);
        UUID id = UUID.randomUUID();
        int partition = 1;
        double retries = counter("credit.risk.retries");
        try (var admin = kafkaAdmin()) {
            long offset = transactions.execute(tx -> {
                assessments.lockRequest(id);
                long sent = send(id, payload(id, DEMO_CUSTOMER, "10"), partition);
                await().atMost(TIMEOUT).until(() -> counter("credit.risk.retries") > retries);
                awaitBlockedDeliveries(1);
                assertThat(committedOffset(admin, partition)).isLessThanOrEqualTo(sent);
                return sent;
            });

            await().atMost(TIMEOUT).untilAsserted(() ->
                    assertThat(committedOffset(admin, partition)).isEqualTo(offset + 1));
            assertThat(db.queryForObject("select count(*) from assessment where request_id=?", Integer.class, id))
                    .isOne();
            assertThat(assessment(id).get("status").asString()).isEqualTo("ASSESSED");
        }
    }

    @Test
    void routesMalformedJsonToDltAndContinuesOnSamePartition() throws Exception {
        UUID bad = UUID.randomUUID();
        byte[] broken = "{".getBytes(StandardCharsets.UTF_8);
        double retries = counter("credit.risk.retries");
        send(bad, broken, 2);
        UUID good = UUID.randomUUID();
        send(good, payload(good, DEMO_CUSTOMER, "15000"), 2);
        assertDeadLetter(bad, broken, 2);
        assertThat(assessment(good).get("status").asString()).isEqualTo("ASSESSED");
        assertThat(get("/assessments/" + bad).statusCode()).isEqualTo(404);
        assertThat(counter("credit.risk.retries")).isEqualTo(retries);
    }

    @Test
    void retriesTemporaryFailureAndRoutesExhaustedFailureToDlt() throws Exception {
        UUID recovered = UUID.randomUUID();
        UUID exhausted = UUID.randomUUID();
        var failure = new TransientDataAccessResourceException("Simulated connection failure");
        doThrow(failure).doCallRealMethod().when(service).process(command(recovered));
        doThrow(failure, new QueryTimeoutException("Simulated timeout"), failure)
                .when(service).process(command(exhausted));
        double retries = counter("credit.risk.retries");
        send(recovered, payload(recovered, DEMO_CUSTOMER, "10"), 0);
        assertThat(assessment(recovered).get("status").asString()).isEqualTo("ASSESSED");
        byte[] original = payload(exhausted, DEMO_CUSTOMER, "10");
        long exhaustedOffset = send(exhausted, original, 0);
        try (var admin = kafkaAdmin()) {
            assertDeadLetter(exhausted, original, 0);
            await().atMost(TIMEOUT).untilAsserted(() ->
                    assertThat(committedOffset(admin, 0)).isEqualTo(exhaustedOffset + 1));
        }
        assertThat(get("/assessments/" + exhausted).statusCode()).isEqualTo(404);
        assertThat(counter("credit.risk.retries")).isEqualTo(retries + 3);
    }

    @Test
    void retryWaitsForCommitAndRoutesConflictingRequestToDlt() {
        UUID id = UUID.randomUUID();
        double retries = counter("credit.risk.retries");
        var conflictingRequest = new ScoringRequest(id, UUID.fromString(DEMO_CUSTOMER), BigDecimal.valueOf(11));
        byte[] conflict = JSON.writeValueAsBytes(conflictingRequest);
        doThrow(new TransientDataAccessResourceException("Simulated connection failure"))
                .doCallRealMethod().when(service).process(conflictingRequest);

        transactions.executeWithoutResult(tx -> {
            service.process(command(id));
            send(id, conflict, 1);
            awaitBlockedDeliveries(1);
        });

        assertDeadLetter(id, conflict, 1);
        assertThat(assessment(id).get("proposedMonthlyPayment").decimalValue()).isEqualByComparingTo("10");
        assertThat(counter("credit.risk.retries")).isEqualTo(retries + 1);
    }

    @Test
    void spacesFailedDltPublicationsAndCommitsOnlyAfterSuccess() {
        UUID bad = UUID.randomUUID();
        int partition = 0;
        double failures = counter("credit.risk.dlt.publish.failures");
        double published = counter("credit.risk.dead.letters");
        var attempts = new CopyOnWriteArrayList<Long>();
        var allowPublication = new CountDownLatch(1);
        doAnswer(invocation -> {
            attempts.add(System.nanoTime());
            if (attempts.size() <= 2) {
                return CompletableFuture.failedFuture(new IllegalStateException("DLT temporarily unavailable"));
            }
            if (!allowPublication.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("Test did not release DLT publication");
            }
            return invocation.callRealMethod();
        }).when(producer).send(argThat((ProducerRecord<String, byte[]> record) ->
                record.topic().equals(SCORING_TOPIC_V1 + ".DLT") && record.key().equals(bad.toString())));

        byte[] broken = "{".getBytes(StandardCharsets.UTF_8);
        try (var admin = kafkaAdmin()) {
            long offset = send(bad, broken, partition);
            try {
                await().atMost(TIMEOUT).until(() -> attempts.size() == 3);
                assertThat(committedOffset(admin, partition)).isLessThanOrEqualTo(offset);
                assertThat(counter("credit.risk.dead.letters")).isEqualTo(published);
                assertThat(counter("credit.risk.dlt.publish.failures")).isEqualTo(failures + 2);
                for (int i = 1; i < attempts.size(); i++) {
                    assertThat(Duration.ofNanos(attempts.get(i) - attempts.get(i - 1)))
                            .isGreaterThanOrEqualTo(Duration.ofSeconds(1));
                }
            } finally {
                allowPublication.countDown();
            }
            assertDeadLetter(bad, broken, partition);
            await().atMost(TIMEOUT).untilAsserted(() ->
                    assertThat(committedOffset(admin, partition)).isEqualTo(offset + 1));
            assertThat(counter("credit.risk.dead.letters")).isEqualTo(published + 1);
        }
        UUID good = UUID.randomUUID();
        send(good, payload(good, DEMO_CUSTOMER, "15000"), partition);
        assertThat(assessment(good).get("status").asString()).isEqualTo("ASSESSED");
    }

    @Test
    void externalCategoryRaisesRiskAndIsVisibleToSupport() {
        var id = UUID.randomUUID();
        send(id, payload(id, "33333333-3333-4333-8333-333333333333", "1000"), 0);
        var stored = assessment(id);
        assertThat(stored.get("riskLevel").asString()).isEqualTo("HIGH");
        assertThat(stored.get("creditHistory").get("category").intValue()).isEqualTo(4);
        assertThat(stored.get("creditHistory").get("period").asString()).matches("[0-9]{4}-[0-9]{2}");
        assertThat(stored.get("reasons")).extracting(reason -> reason.get("code").asString())
                .containsExactly("DEBT_BURDEN_LOW", "OVERDUE_LOW", "BCRA_CATEGORY_4");
    }

    @Test
    void failedProviderRetriesThenPublishesToDltWithoutSavingRisk() {
        UUID id = UUID.randomUUID();
        var body = payload(id, DEMO_CUSTOMER, "15000");
        doThrow(new ResourceAccessException("BCRA unavailable"))
                .when(historyClient).history("12345678910");
        send(id, body, 1);
        assertDeadLetter(id, body, 1);
        verify(historyClient, times(3)).history("12345678910");
        assertThat(assessments.findById(id)).isEmpty();
    }

    private Admin kafkaAdmin() {
        return Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()));
    }

    private long committedOffset(Admin admin, int partition) {
        var offsets = admin.listConsumerGroupOffsets("credit-risk-scorer-v1").partitionsToOffsetAndMetadata()
                .toCompletionStage().toCompletableFuture().orTimeout(5, TimeUnit.SECONDS).join();
        var committed = offsets.get(new TopicPartition(SCORING_TOPIC_V1, partition));
        return committed == null ? -1 : committed.offset();
    }

    private void awaitBlockedDeliveries(int count) {
        await().pollInSameThread().atMost(TIMEOUT).until(() -> db.queryForObject("""
                select count(*) from pg_locks
                where locktype = 'advisory' and not granted
                  and pg_backend_pid() = any(pg_blocking_pids(pid))
                """, Integer.class) == count);
    }

    private ScoringRequest command(UUID id) {
        return new ScoringRequest(id, UUID.fromString(DEMO_CUSTOMER), BigDecimal.TEN);
    }

    private long send(UUID key, byte[] body, int partition) {
        return producer.send(SCORING_TOPIC_V1, partition, key.toString(), body)
                .orTimeout(10, TimeUnit.SECONDS).join().getRecordMetadata().offset();
    }

    private void assertDeadLetter(UUID key, byte[] body, int sourcePartition) {
        var properties = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        try (var consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new ByteArrayDeserializer())) {
            var partition = new TopicPartition(SCORING_TOPIC_V1 + ".DLT", sourcePartition);
            consumer.assign(List.of(partition));
            consumer.seekToBeginning(List.of(partition));
            var original = await().atMost(TIMEOUT).until(() -> consumer.poll(Duration.ofMillis(250))
                    .records(partition).stream().filter(record -> key.toString().equals(record.key()))
                    .findFirst().orElse(null), Objects::nonNull);
            assertOriginal(original, body);
        }
    }

    private void assertOriginal(ConsumerRecord<String, byte[]> record, byte[] body) {
        assertThat(record.value()).isEqualTo(body);
        assertThat(record.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_TOPIC).value())
                .isEqualTo(SCORING_TOPIC_V1.getBytes(StandardCharsets.UTF_8));
    }

    private double counter(String name) {
        return metrics.get(name).counter().count();
    }

    private JsonNode assessment(UUID id) {
        var response = await().atMost(TIMEOUT).until(() -> get("/assessments/" + id),
                result -> result.statusCode() == 200);
        return JSON.readTree(response.body());
    }

    private HttpResponse<String> get(String path) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1" + path);
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private byte[] payload(UUID requestId, String customerId, String payment) {
        return """
                {"requestId":"%s","customerId":"%s","proposedMonthlyPayment":%s}
                """.formatted(requestId, customerId, payment).getBytes(StandardCharsets.UTF_8);
    }
}
