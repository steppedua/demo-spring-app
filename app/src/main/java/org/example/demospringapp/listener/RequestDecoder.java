package org.example.demospringapp.listener;

import lombok.experimental.UtilityClass;
import org.example.demospringapp.dto.ScoringRequest;
import org.example.demospringapp.exception.InvalidRequestException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

@UtilityClass
public class RequestDecoder {
    private static final ObjectReader READER = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build().readerFor(ScoringRequest.class);

    static ScoringRequest decode(String key, byte[] payload) {
        if (payload == null) {
            throw new InvalidRequestException("Пустое сообщение.");
        }
        ScoringRequest request;
        try {
            request = READER.readValue(payload);
        } catch (JacksonException invalid) {
            throw new InvalidRequestException("Сообщение не соответствует формату заявки на расчёт риска.", invalid);
        }
        if (request == null) {
            throw new InvalidRequestException("Ожидается JSON-объект заявки.");
        }
        if (!request.requestId().toString().equalsIgnoreCase(key)) {
            throw new InvalidRequestException("Ключ Kafka должен совпадать с requestId.");
        }
        return request;
    }
}
