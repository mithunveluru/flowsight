package com.flowsight.analytics;

import com.flowsight.entity.TransactionCategory;
import com.flowsight.exception.FlowsightException;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Parses CSV bank exports via header-driven column mapping (no per-bank branches).
// Rows whose amount can't be resolved are reported as errors, never coerced to zero.
@Service
@Slf4j
@RequiredArgsConstructor
public class CsvParserService {

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy"),
        DateTimeFormatter.ofPattern("d/M/yyyy"),
        DateTimeFormatter.ofPattern("dd MMM yyyy"),
        DateTimeFormatter.ofPattern("d MMM yyyy")
    );
    private static final DateTimeFormatter MONTH_FIRST = DateTimeFormatter.ofPattern("M/d/yyyy");
    private static final Pattern SLASH_DATE = Pattern.compile("(\\d{1,2})/(\\d{1,2})/\\d{4}");
    // the amount column is DECIMAL(19,4)
    private static final int MAX_WHOLE_DIGITS = 15;

    private final StatementFormatDetector statementFormatDetector;
    private final BalanceDeltaCalculator balanceDeltaCalculator;
    private final ReconstructedTransactionMapper reconstructedTransactionMapper;

    public ParseResult parse(MultipartFile file) throws IOException {
        List<CsvRow> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        try (BufferedReader reader = openWithoutByteOrderMark(file);
             CSVParser parser = CSVFormat.DEFAULT
                 .builder()
                 .setHeader()
                 .setAllowMissingColumnNames(true)
                 .setSkipHeaderRecord(true)
                 .setTrim(true)
                 .setIgnoreEmptyLines(true)
                 .build()
                 .parse(reader)) {

            StatementFormatDetector.DetectionResult detection =
                statementFormatDetector.detect(parser.getHeaderNames());
            List<CSVRecord> records = parser.getRecords();
            boolean monthFirst = isMonthFirst(records, detection.getDateColumn());

            switch (detection.getFormat()) {
                case BALANCE_ONLY    -> parseBalanceOnly(records, detection, monthFirst, rows, errors);
                case EXPLICIT_AMOUNT -> parseExplicitAmount(records, detection, monthFirst, rows, errors);
                case UNKNOWN         -> errors.add(
                    "Unrecognized CSV header layout: " + parser.getHeaderNames()
                    + ". Expected one of date+description+amount, date+description+debit+credit, "
                    + "or date+description+balance.");
            }
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            log.warn("CSV import rejected: {}", e.getMessage());
            throw new FlowsightException(
                "This file is not valid CSV. Check for an unclosed quote or a broken header row.",
                HttpStatus.BAD_REQUEST);
        }

        return new ParseResult(rows, errors);
    }

    // Excel's "CSV UTF-8" starts with a byte-order mark, which would become part of the first header
    private BufferedReader openWithoutByteOrderMark(MultipartFile file) throws IOException {
        BufferedReader reader = new BufferedReader(
            new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8));
        reader.mark(1);
        if (reader.read() != '\uFEFF') reader.reset();
        return reader;
    }

    // 03/04 is ambiguous on its own, so one order is chosen for the whole file: month first only when
    // some date cannot be day first and none contradicts it.
    private boolean isMonthFirst(List<CSVRecord> records, String dateColumn) {
        boolean monthFirst = false;
        for (CSVRecord record : records) {
            String raw = get(record, dateColumn);
            Matcher m = raw == null ? null : SLASH_DATE.matcher(raw);
            if (m == null || !m.matches()) continue;
            if (Integer.parseInt(m.group(1)) > 12) return false;
            if (Integer.parseInt(m.group(2)) > 12) monthFirst = true;
        }
        return monthFirst;
    }

    private void parseExplicitAmount(List<CSVRecord> records,
                                     StatementFormatDetector.DetectionResult detection,
                                     boolean monthFirst,
                                     List<CsvRow> rows,
                                     List<String> errors) {
        int rowNumber = 1;
        for (CSVRecord record : records) {
            rowNumber++;
            try {
                CsvRow row = parseOneExplicitAmount(record, detection, monthFirst);
                rows.add(row);
            } catch (Exception e) {
                String msg = "Row " + rowNumber + ": " + e.getMessage();
                errors.add(msg);
                log.warn("CSV import skipped {}", msg);
            }
        }
    }

    private CsvRow parseOneExplicitAmount(CSVRecord record,
                                          StatementFormatDetector.DetectionResult d,
                                          boolean monthFirst) {
        String dateStr = get(record, d.getDateColumn());
        if (dateStr == null) throw new IllegalArgumentException("Date is empty");
        LocalDate date = parseDate(dateStr, monthFirst);

        String description = get(record, d.getDescriptionColumn());
        if (description == null) {
            throw new IllegalArgumentException("Required columns (date, description) missing or empty");
        }

        BigDecimal amountRaw = parseMoneyStrict(get(record, d.getAmountColumn()), "amount");
        BigDecimal debitRaw  = parseMoneyStrict(get(record, d.getDebitColumn()),  "debit");
        BigDecimal creditRaw = parseMoneyStrict(get(record, d.getCreditColumn()), "credit");
        String typeStr       = get(record, d.getTypeColumn());

        Resolution r = resolveAmount(amountRaw, debitRaw, creditRaw, typeStr);

        String merchant = get(record, findHeader(record, "merchant"));

        return CsvRow.builder()
            .date(date)
            .description(description)
            .amount(r.amount)
            .isDebit(r.isDebit)
            .merchant(merchant)
            .category(parseCategory(get(record, findHeader(record, "category"))))
            .rawText(record.toString())
            .build();
    }

    // resolve amount + direction; throws rather than returning a silent zero
    private Resolution resolveAmount(BigDecimal amount,
                                     BigDecimal debit,
                                     BigDecimal credit,
                                     String typeStr) {
        // debit/credit columns: the column decides direction, the cell is abs()'d
        // so banks exporting debits as negative or positive both work
        boolean debitFilled  = debit  != null && debit.signum()  != 0;
        boolean creditFilled = credit != null && credit.signum() != 0;
        if (debitFilled && creditFilled) {
            // exports never fill both; pick the larger magnitude and warn
            log.warn("Row has both debit ({}) and credit ({}) populated; using larger magnitude", debit, credit);
            BigDecimal d = debit.abs();
            BigDecimal c = credit.abs();
            return d.compareTo(c) >= 0
                ? new Resolution(d, true)
                : new Resolution(c, false);
        }
        if (debitFilled)  return new Resolution(debit.abs(),  true);
        if (creditFilled) return new Resolution(credit.abs(), false);

        if (amount != null) {
            // explicit type column wins over sign
            if (typeStr != null) {
                return new Resolution(amount.abs(), parseDirection(typeStr, true));
            }
            // no type column: negative sign = debit
            return new Resolution(amount.abs(), amount.signum() < 0);
        }

        throw new IllegalArgumentException(
            "No amount, debit, or credit value found - row produces zero, refusing to import");
    }

    // true = debit; defaults to defaultDebit when ambiguous
    private boolean parseDirection(String typeStr, boolean defaultDebit) {
        String t = typeStr.trim().toLowerCase(Locale.ROOT);
        if (t.equals("debit") || t.equals("dr") || t.equals("d") || t.equals("withdrawal")
            || t.equals("expense") || t.equals("out")) return true;
        if (t.equals("credit") || t.equals("cr") || t.equals("c") || t.equals("deposit")
            || t.equals("income") || t.equals("in")) return false;
        return defaultDebit;
    }

    // our own names only (as exported or as shown in the app); a bank's other labels are ignored
    private TransactionCategory parseCategory(String raw) {
        if (raw == null) return null;
        for (TransactionCategory c : TransactionCategory.values()) {
            if (c != TransactionCategory.UNCATEGORIZED
                && (c.name().equalsIgnoreCase(raw) || c.getDisplayName().equalsIgnoreCase(raw))) return c;
        }
        return null;
    }

    // strict: throws on unparseable so the row is rejected, not silently zeroed
    private BigDecimal parseMoneyStrict(String raw, String columnName) {
        if (raw == null || raw.isBlank() || raw.equals("-")) return null;
        String cleaned = raw.replaceAll("[₹$€£,\\s]", "");
        BigDecimal value;
        try {
            value = new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                "invalid " + columnName + " value '" + raw + "'");
        }
        if (value.precision() - value.scale() > MAX_WHOLE_DIGITS) {
            throw new IllegalArgumentException(columnName + " value '" + raw + "' is too large");
        }
        return value;
    }

    private void parseBalanceOnly(List<CSVRecord> records,
                                  StatementFormatDetector.DetectionResult detection,
                                  boolean monthFirst,
                                  List<CsvRow> rows,
                                  List<String> errors) {
        List<BalanceDeltaCalculator.BalanceRow> buffer = new ArrayList<>();
        int rowNumber = 1;
        for (CSVRecord record : records) {
            rowNumber++;
            String rawDate = get(record, detection.getDateColumn());
            String desc    = get(record, detection.getDescriptionColumn());
            String balStr  = get(record, detection.getBalanceColumn());

            if (rawDate == null || balStr == null) {
                errors.add("Row " + rowNumber + ": missing date or balance");
                continue;
            }

            LocalDate date;
            BigDecimal balance;
            try {
                date = parseDate(rawDate, monthFirst);
            } catch (Exception e) {
                errors.add("Row " + rowNumber + ": " + e.getMessage());
                continue;
            }
            balance = parseMoney(balStr);
            if (balance == null) {
                errors.add("Row " + rowNumber + ": invalid balance value '" + balStr + "'");
                continue;
            }

            buffer.add(BalanceDeltaCalculator.BalanceRow.builder()
                .date(date)
                .description(desc == null ? "" : desc)
                .balance(balance)
                .sourceRowNumber(rowNumber)
                .rawText(record.toString())
                .build());
        }

        BalanceDeltaCalculator.Result result = balanceDeltaCalculator.reconstruct(buffer);
        for (BalanceDeltaCalculator.ReconstructedTransaction tx : result.getTransactions()) {
            rows.add(reconstructedTransactionMapper.toCsvRow(tx));
        }
        errors.addAll(result.getWarnings());
    }

    private String get(CSVRecord r, String header) {
        if (header == null) return null;
        try {
            String val = r.get(header);
            return (val == null || val.isBlank()) ? null : val.trim();
        } catch (Exception e) {
            return null;
        }
    }

    // case-insensitive lookup for optional columns not surfaced by the detector
    private String findHeader(CSVRecord r, String name) {
        return r.getParser().getHeaderNames().stream()
            .filter(h -> h != null && h.equalsIgnoreCase(name))
            .findFirst()
            .orElse(null);
    }

    private LocalDate parseDate(String raw, boolean monthFirst) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Date is empty");
        if (monthFirst && SLASH_DATE.matcher(raw.trim()).matches()) return LocalDate.parse(raw.trim(), MONTH_FIRST);
        for (DateTimeFormatter fmt : DATE_FORMATS) {
            try {
                return LocalDate.parse(raw.trim(), fmt);
            } catch (DateTimeParseException ignored) {}
        }
        throw new IllegalArgumentException("Unrecognized date format: " + raw);
    }

    // lenient: null on blank/unparseable
    private BigDecimal parseMoney(String raw) {
        if (raw == null || raw.isBlank() || raw.equals("-")) return null;
        String cleaned = raw.replaceAll("[₹$€£,\\s]", "");
        try {
            BigDecimal value = new BigDecimal(cleaned);
            return value.precision() - value.scale() > MAX_WHOLE_DIGITS ? null : value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private record Resolution(BigDecimal amount, boolean isDebit) {}

    @Value
    @Builder
    public static class CsvRow {
        LocalDate date;
        String description;
        BigDecimal amount;
        boolean isDebit;
        String merchant;
        TransactionCategory category; // named by the file, null when absent or unknown
        String rawText;
    }

    @Value
    public static class ParseResult {
        List<CsvRow> rows;
        List<String> errors;
    }
}
