package org.example.credithistory.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreditHistoryPeriod(
        @JsonProperty("periodo") @JsonFormat(pattern = "uuuuMM") YearMonth period,
        @JsonProperty("entidades") List<CreditorRecord> creditors) {
    public CreditHistoryPeriod {
        Objects.requireNonNull(period, "Missing BCRA period");
        creditors = List.copyOf(creditors);
    }
}
