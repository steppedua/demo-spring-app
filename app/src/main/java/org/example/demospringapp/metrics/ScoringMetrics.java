package org.example.demospringapp.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.example.demospringapp.dto.AssessmentResultDto;
import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.RiskLevel;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class ScoringMetrics {
    private final MeterRegistry registry;
    private final Counter duplicates;
    private final Counter retries;
    private final Counter deadLetters;
    private final Counter deadLetterPublishFailures;
    private final Timer duration;

    public ScoringMetrics(MeterRegistry registry) {
        this.registry = registry;
        for (RiskLevel level : RiskLevel.values()) {
            outcomes(level.name());
        }
        outcomes(AssessmentStatus.INSUFFICIENT_DATA.name());
        outcomes(AssessmentStatus.CUSTOMER_NOT_FOUND.name());
        duplicates = registry.counter("credit.risk.duplicates");
        retries = registry.counter("credit.risk.retries");
        deadLetters = registry.counter("credit.risk.dead.letters");
        deadLetterPublishFailures = registry.counter("credit.risk.dlt.publish.failures");
        duration = Timer.builder("credit.risk.processing")
                .description("Duration of a new committed assessment, including database access")
                .publishPercentileHistogram().register(registry);
    }

    public void processed(AssessmentResultDto result, long elapsedNanos) {
        if (result.duplicate()) {
            duplicates.increment();
            return;
        }
        String outcome = result.level() == null ? result.status().name() : result.level().name();
        outcomes(outcome).increment();
        duration.record(elapsedNanos, TimeUnit.NANOSECONDS);
    }

    public void retryScheduled() {
        retries.increment();
    }

    public void sentToDeadLetterTopic() {
        deadLetters.increment();
    }

    public void deadLetterPublicationFailed() {
        deadLetterPublishFailures.increment();
    }

    private Counter outcomes(String outcome) {
        return registry.counter("credit.risk.assessments", "outcome", outcome);
    }
}
