package org.example.demospringapp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.credithistory.CreditHistoryClient;
import org.example.credithistory.dto.CreditorRecord;
import org.example.credithistory.dto.CreditHistoryReport;
import org.example.demospringapp.dto.CreditHistoryDto;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class CreditHistoryService {
    private static final Comparator<CreditHistoryDto> WORST_FIRST = Comparator
            .comparing(CreditHistoryDto::category, Comparator.reverseOrder())
            .thenComparing(CreditHistoryDto::period, Comparator.reverseOrder())
            .thenComparing(CreditHistoryDto::creditor);

    private final CreditHistoryClient client;

    public CreditHistoryDto lookup(String identification, YearMonth asOf) {
        if (identification == null) {
            log.info("BCRA lookup skipped because the customer has no BCRA identifier");
            return null;
        }
        var source = client.baseUrl().toString();
        var firstMonth = asOf.minusMonths(11);
        Optional<CreditHistoryReport> report;
        try {
            report = client.history(identification);
        } catch (RestClientException failure) {
            log.warn("BCRA lookup failed provider={} httpStatus={} cause={}", source,
                    failure instanceof RestClientResponseException response ? response.getStatusCode().value() : null,
                    failure.getMostSpecificCause().getClass().getSimpleName());
            throw failure;
        }
        var history = report.stream()
                .flatMap(result -> result.periods().stream())
                .filter(row -> !row.period().isBefore(firstMonth) && !row.period().isAfter(asOf))
                .flatMap(row -> row.creditors().stream()
                        .filter(CreditorRecord::confirmed)
                        .map(record -> new CreditHistoryDto(source, record.category(), row.period().toString(),
                                record.creditor())))
                .min(WORST_FIRST)
                .orElseGet(() -> new CreditHistoryDto(source, null, null, null));
        log.info("BCRA lookup completed provider={} reportFound={} confirmedCategory={} period={}",
                source, report.isPresent(), history.category(), history.period());
        return history;
    }
}
