package org.example.demospringapp.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.example.demospringapp.metrics.ScoringMetrics;
import org.example.demospringapp.service.AssessmentService;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import static org.example.demospringapp.config.KafkaConfiguration.SCORING_TOPIC_V1;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScoringListener {
    private final AssessmentService processor;
    private final ScoringMetrics metrics;

    @KafkaListener(topics = SCORING_TOPIC_V1, groupId = "${spring.kafka.consumer.group-id}")
    public void receive(ConsumerRecord<String, byte[]> record, Acknowledgment acknowledgment) {
        var request = RequestDecoder.decode(record.key(), record.value());
        long start = System.nanoTime();
        try (var ignored = MDC.putCloseable("requestId", request.requestId().toString())) {
            var result = processor.process(request);
            metrics.processed(result, System.nanoTime() - start);
            acknowledgment.acknowledge();
            log.info("Kafka record acknowledged status={} duplicate={} partition={} offset={}",
                    result.status(), result.duplicate(), record.partition(), record.offset());
        }
    }
}
