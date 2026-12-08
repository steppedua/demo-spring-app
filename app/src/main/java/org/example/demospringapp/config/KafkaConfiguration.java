package org.example.demospringapp.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.example.demospringapp.dto.UuidTextConverter;
import org.example.demospringapp.exception.InvalidRequestException;
import org.example.demospringapp.exception.RequestConflictException;
import org.example.demospringapp.metrics.ScoringMetrics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;

import java.util.Map;

@Slf4j
@Configuration
public class KafkaConfiguration {
    public static final String SCORING_TOPIC_V1 = "credit-risk-scorer-v1_topic";
    private static final String SCORING_ERRORS_TOPIC_V1 = SCORING_TOPIC_V1 + ".DLT";
    private static final long RETRY_DELAY_MS = 1000L;

    @Bean
    public KafkaAdmin.NewTopics scoringTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(SCORING_TOPIC_V1).partitions(3).replicas(1).build(),
                TopicBuilder.name(SCORING_ERRORS_TOPIC_V1).partitions(3).replicas(1).build());
    }

    @Bean
    public CommonDelegatingErrorHandler scoringErrorHandler(KafkaTemplate<String, byte[]> template, ScoringMetrics metrics) {
        var recoverer = deadLetterRecoverer(template, metrics);
        var backOff = new DefaultBackOffHandler() {
            @Override
            public void onNextBackOff(MessageListenerContainer container, Exception error, long interval) {
                metrics.retryScheduled();
                super.onNextBackOff(container, error, interval);
            }
        };
        var retries = new DefaultErrorHandler(recoverer, new FixedBackOff(RETRY_DELAY_MS, 2L), backOff);
        retries.setCommitRecovered(true);
        retries.setResetStateOnExceptionChange(false);
        retries.setResetStateOnRecoveryFailure(false);

        var immediate = new DefaultErrorHandler(recoverer, new FixedBackOff(0L, 0L));
        immediate.setCommitRecovered(true);
        var handler = new CommonDelegatingErrorHandler(retries);
        handler.setCauseChainTraversing(true);
        handler.setErrorHandlers(Map.of(
                InvalidRequestException.class, immediate,
                RequestConflictException.class, immediate));
        return handler;
    }

    private ConsumerRecordRecoverer deadLetterRecoverer(KafkaTemplate<String, byte[]> template, ScoringMetrics metrics) {
        var publisher = new DeadLetterPublishingRecoverer(template,
                (record, error) -> new TopicPartition(SCORING_ERRORS_TOPIC_V1, record.partition()));
        publisher.setFailIfSendResultIsError(true);
        var publicationBackOff = new DefaultBackOffHandler();
        return (record, error) -> {
            try {
                publisher.accept(record, error);
            } catch (RuntimeException failure) {
                metrics.deadLetterPublicationFailed();
                publicationBackOff.onNextBackOff(null, failure, RETRY_DELAY_MS);
                throw failure;
            }
            metrics.sentToDeadLetterTopic();
            var requestId = record.key() instanceof String key ? UuidTextConverter.parse(key).orElse(null) : null;
            log.warn("Sent to {} requestIdFromKey={} partition={} offset={}",
                    SCORING_ERRORS_TOPIC_V1, requestId, record.partition(), record.offset());
        };
    }
}
