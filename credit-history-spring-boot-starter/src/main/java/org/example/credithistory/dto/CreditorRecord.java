package org.example.credithistory.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreditorRecord(
        @JsonProperty("entidad") String creditor,
        @JsonProperty("situacion") Integer category,
        @JsonProperty("enRevision") Boolean underReview,
        @JsonProperty("procesoJud") Boolean underJudicialReview) {
    public CreditorRecord {
        if (creditor == null || creditor.isBlank() || category == null || category < 1 || category > 5) {
            throw new IllegalArgumentException("Invalid BCRA creditor or situation");
        }
    }

    public boolean confirmed() {
        return Boolean.FALSE.equals(underReview) && Boolean.FALSE.equals(underJudicialReview);
    }
}
