package org.example.demospringapp.listener;

import org.example.demospringapp.exception.InvalidRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestDecoderTest {
    private static final String ID = "e0b1b245-85f3-4ba3-988b-6e25d9ca3897";

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "1.001", "1000000000000", "\"15000\"", "true"})
    void rejectsInvalidPayment(String payment) {
        assertThatThrownBy(() -> RequestDecoder.decode(ID, payload(payment, "")))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejectsAmbiguousAndIncompleteMessages() {
        for (byte[] invalid : new byte[][]{null, "null".getBytes(StandardCharsets.UTF_8),
                "{}".getBytes(StandardCharsets.UTF_8), payload("1", ",\"extra\":1"),
                payload("1", ",\"proposedMonthlyPayment\":2")}) {
            assertThatThrownBy(() -> RequestDecoder.decode(ID, invalid)).isInstanceOf(InvalidRequestException.class);
        }
        assertThatThrownBy(() -> RequestDecoder.decode(UUID.randomUUID().toString(), payload("1", "")))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void acceptsPositivePaymentWithCents() {
        assertThat(RequestDecoder.decode(ID, payload("0.01", "")).proposedMonthlyPayment())
                .isEqualByComparingTo("0.01");
    }

    @Test
    void acceptsUppercaseHexDigitsInTheKafkaKey() {
        assertThat(RequestDecoder.decode(ID.toUpperCase(Locale.ROOT), payload("1", "")).requestId())
                .isEqualTo(UUID.fromString(ID));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1-2-3-4-5", "AAAAAAAAAAAAAAAAAAAAAA==", " 11111111-1111-4111-8111-111111111111 "})
    void requiresTextualUuidsInTheMessage(String customerId) {
        byte[] message = """
                {"requestId":"%s","customerId":"%s","proposedMonthlyPayment":1}
                """.formatted(ID, customerId).getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> RequestDecoder.decode(ID, message)).isInstanceOf(InvalidRequestException.class);
    }

    private byte[] payload(String payment, String extraFields) {
        return """
                {"requestId":"%s","customerId":"%s","proposedMonthlyPayment":%s%s}
                """.formatted(ID, ID, payment, extraFields).getBytes(StandardCharsets.UTF_8);
    }
}
