package com.flowsight.analytics;

import com.flowsight.exception.FlowsightException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvParserServiceTest {

    private final CsvParserService parser = new CsvParserService(
        new StatementFormatDetector(), new BalanceDeltaCalculator(), new ReconstructedTransactionMapper());

    private CsvParserService.ParseResult parse(String csv) throws IOException {
        return parser.parse(new MockMultipartFile("file", "s.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void oneMonthFirstDate_decidesTheWholeFile() throws IOException {
        var rows = parse("Date,Description,Amount\n03/04/2026,Cafe,-5\n03/25/2026,Rent,-900").getRows();
        assertThat(rows).extracting(CsvParserService.CsvRow::getDate)
            .containsExactly(LocalDate.of(2026, 3, 4), LocalDate.of(2026, 3, 25));
    }

    @Test
    void ambiguousDates_stayDayFirst() throws IOException {
        var rows = parse("Date,Description,Amount\n03/04/2026,Cafe,-5\n25/03/2026,Rent,-900").getRows();
        assertThat(rows).extracting(CsvParserService.CsvRow::getDate)
            .containsExactly(LocalDate.of(2026, 4, 3), LocalDate.of(2026, 3, 25));
    }

    @Test
    void unclosedQuote_isTheClientsError() {
        assertThatThrownBy(() -> parse("Date,Description,Amount\n2026-11-04,\"unterminated,5"))
            .isInstanceOf(FlowsightException.class).hasMessageContaining("not valid CSV");
    }

    @Test
    void blankHeaderCell_isIgnored() throws IOException {
        assertThat(parse("Date,Description,,Amount\n2026-11-04,Cafe,x,-5").getRows()).hasSize(1);
    }

    @Test
    void impossiblyLargeAmount_failsOnlyItsRow() throws IOException {
        var result = parse("Date,Description,Amount\n2026-11-04,Cafe,-5\n2026-11-05,Typo,-99999999999999999");
        assertThat(result.getRows()).hasSize(1);
        assertThat(result.getErrors()).singleElement().asString().contains("too large");
    }
}
