package io.github.luigiiorio.jobfinder.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import io.github.luigiiorio.jobfinder.company.CompanyRepository;
import io.github.luigiiorio.jobfinder.company.Scanned;
import org.junit.jupiter.api.Test;

class ScanLineTest {

    private final CompanyRepository companies = mock(CompanyRepository.class);

    @Test
    void saysTheNumbersRoundedDown() {
        when(companies.countScanned()).thenReturn(new Scanned(154, 12_874L));
        assertThat(new ScanLine(companies, List.of("07:00", "19:00")).inWords())
                .isEqualTo("12,000+ openings from 150+ tech companies, scanned twice a day");
        assertThat(new ScanLine(companies, List.of("07:00")).inWords()).endsWith("scanned every day");
    }

    @Test
    void saysNothingBeforeTheFirstSync() {
        when(companies.countScanned()).thenReturn(new Scanned(0, null));
        assertThat(new ScanLine(companies, List.of("07:00")).inWords()).isNull();
    }
}
