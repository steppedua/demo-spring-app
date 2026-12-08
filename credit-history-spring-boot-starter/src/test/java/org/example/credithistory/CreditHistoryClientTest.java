package org.example.credithistory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CreditHistoryClientTest {
    private static final String ID = "12345678912";
    private static final URI BASE = URI.create("https://bcra.example.test");
    private static final String URL = BASE + "/centraldedeudores/v1.0/Deudas/Historicas/" + ID;
    private static final String REPORT = """
            {"status":200,"results":{"identificacion":12345678912,"denominacion":"Cliente Demo",
              "periodos":[{"periodo":"202601","entidades":[{"entidad":"Banco Demo","situacion":3,
                "enRevision":false,"procesoJud":false,"monto":35.0}]}]}}
            """;
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final CreditHistoryClient client = new CreditHistoryClient(builder, BASE);

    @Test
    void readsOfficialShapeAndIgnoresUnneededReportFields() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(REPORT, MediaType.APPLICATION_JSON));
        var period = client.history(ID).orElseThrow().periods().getFirst();
        assertThat(period.period()).isEqualTo(YearMonth.of(2026, 1));
        assertThat(period.creditors().getFirst().confirmed()).isTrue();
        server.verify();
    }

    @Test
    void returnsEmptyForDocumentedNoDataResponse() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"status":404,"errorMessages":["No se encontró datos para la identificación ingresada."]}
                        """));
        assertThat(client.history(ID)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "null", "{\"status\":200,\"results\":{\"identificacion\":12345678910,\"periodos\":[]}}"})
    void rejectsInvalidOrMismatchedSuccess(String body) {
        server.expect(requestTo(URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.history(ID)).isInstanceOf(RestClientException.class);
    }

    @Test
    void treatsAnUnrelated404AndUnavailableServiceAsTechnicalErrors() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_HTML).body("Not found"));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> client.history(ID)).isInstanceOf(RestClientException.class);
        assertThatThrownBy(() -> client.history(ID)).isInstanceOf(RestClientException.class);
        server.verify();
    }
}
