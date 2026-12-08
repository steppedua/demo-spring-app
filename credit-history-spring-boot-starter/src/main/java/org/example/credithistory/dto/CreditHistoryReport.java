package org.example.credithistory.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreditHistoryReport(
        @JsonProperty("identificacion") String identification,
        @JsonProperty("periodos") List<CreditHistoryPeriod> periods) {
    public CreditHistoryReport {
        periods = List.copyOf(periods);
    }
}
