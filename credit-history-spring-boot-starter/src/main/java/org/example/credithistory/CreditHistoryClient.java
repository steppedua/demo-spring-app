package org.example.credithistory;

import org.example.credithistory.dto.BcraHistoryResponse;
import org.example.credithistory.dto.CreditHistoryReport;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.URI;
import java.util.Optional;

public final class CreditHistoryClient {
    private final RestClient rest;
    private final URI baseUrl;

    public CreditHistoryClient(RestClient.Builder builder, URI baseUrl) {
        if (baseUrl.getHost() == null || !("http".equals(baseUrl.getScheme()) || "https".equals(baseUrl.getScheme()))
                || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null || baseUrl.getFragment() != null) {
            throw new IllegalArgumentException("Expected an HTTP(S) base URL without credentials, query or fragment");
        }
        this.baseUrl = baseUrl;
        this.rest = builder.clone().baseUrl(baseUrl).build();
    }

    public URI baseUrl() {
        return baseUrl;
    }

    public Optional<CreditHistoryReport> history(String identification) {
        if (identification == null || !identification.matches("[0-9]{11}")) {
            throw new IllegalArgumentException("BCRA identification must contain 11 digits");
        }
        var response = rest.get()
                .uri("/centraldedeudores/v1.0/Deudas/Historicas/{id}", identification)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(HttpStatus.NOT_FOUND::equals, (request, missing) -> { /* validate the BCRA envelope below */ })
                .toEntity(BcraHistoryResponse.class);
        var body = response.getBody();
        if (body == null || body.status() == null || body.status() != response.getStatusCode().value()) {
            throw new RestClientException("Missing or inconsistent BCRA history status");
        }
        if (body.status() == 404 && body.errorMessages() != null && !body.errorMessages().isEmpty()) {
            return Optional.empty();
        }
        if (body.status() != 200 || body.results() == null || !identification.equals(body.results().identification())) {
            throw new RestClientException("BCRA did not return history for the requested identification");
        }
        return Optional.of(body.results());
    }
}
