package org.example.demospringapp.service;

import org.example.credithistory.CreditHistoryClient;
import org.example.credithistory.dto.CreditHistoryPeriod;
import org.example.credithistory.dto.CreditHistoryReport;
import org.example.credithistory.dto.CreditorRecord;
import org.example.demospringapp.dto.CreditHistoryDto;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CreditHistoryServiceTest {
    private static final String ID = "12345678910";
    private static final String SOURCE = "https://bcra.example.test";
    private static final YearMonth AS_OF = YearMonth.of(2026, 12);
    private final CreditHistoryClient client = mock();
    private final CreditHistoryService service = new CreditHistoryService(client);

    @Test
    void checksTwelveCalendarMonthsAndRequiresConfirmedRecords() {
        givenPeriods(period(-12, confirmed(5)), period(-11, confirmed(3)), period(0, confirmed(1)),
                period(1, confirmed(5)), period(-2,
                        new CreditorRecord("Demo", 5, true, false), new CreditorRecord("Demo", 5, false, true),
                        new CreditorRecord("Demo", 5, null, false)));
        assertThat(service.lookup(ID, AS_OF)).isEqualTo(new CreditHistoryDto(SOURCE, 3, "2026-01", "Demo"));
    }

    @Test
    void breaksCategoryTiesByLatestMonthThenCreditorName() {
        givenPeriods(period(0, confirmed(4), new CreditorRecord("Banco A", 4, false, false)),
                period(-1, new CreditorRecord("A", 4, false, false)));
        assertThat(service.lookup(ID, AS_OF)).isEqualTo(new CreditHistoryDto(SOURCE, 4, "2026-12", "Banco A"));
    }

    @Test
    void distinguishesMissingIdentifierFromLookupWithoutUsableRecords() {
        assertThat(service.lookup(null, AS_OF)).isNull();
        verifyNoInteractions(client);
        givenPeriods(period(-12, confirmed(4)));
        assertThat(service.lookup(ID, AS_OF)).isEqualTo(new CreditHistoryDto(SOURCE, null, null, null));
    }

    private void givenPeriods(CreditHistoryPeriod... periods) {
        when(client.baseUrl()).thenReturn(URI.create(SOURCE));
        when(client.history(ID)).thenReturn(Optional.of(new CreditHistoryReport(ID, List.of(periods))));
    }

    private CreditHistoryPeriod period(int offset, CreditorRecord... creditors) {
        return new CreditHistoryPeriod(AS_OF.plusMonths(offset), List.of(creditors));
    }

    private CreditorRecord confirmed(int category) {
        return new CreditorRecord("Demo", category, false, false);
    }
}
