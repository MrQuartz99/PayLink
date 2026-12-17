package com.paylink.reconciliation.application;

import com.paylink.reconciliation.domain.SettlementRecord;
import com.paylink.reconciliation.domain.SettlementStatus;
import com.paylink.shared.BusinessRuleException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Parses nightly biller settlement CSV files (docs/billers/*.md section 7) by header name so all
 * billers are handled uniformly regardless of their subscriber column name.
 */
@Component
public class SettlementCsvParser {

    private static final List<String> REQUIRED_COLUMNS =
            List.of(
                    "payment_ref",
                    "biller_reference",
                    "amount",
                    "currency",
                    "status",
                    "settled_at");

    public List<SettlementRecord> parse(InputStream csvStream) {
        if (csvStream == null) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV", "Settlement CSV stream must not be null");
        }
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(csvStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.isBlank()) {
                throw new BusinessRuleException(
                        "INVALID_SETTLEMENT_CSV", "Settlement CSV is empty or missing header row");
            }
            Map<String, Integer> headerIndex = parseHeader(stripBom(headerLine));
            List<SettlementRecord> records = new ArrayList<>();
            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                records.add(parseRow(line, lineNumber, headerIndex));
            }
            return List.copyOf(records);
        } catch (IOException ex) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV", "Failed to read settlement CSV: " + ex.getMessage());
        }
    }

    private static Map<String, Integer> parseHeader(String headerLine) {
        String[] rawColumns = headerLine.split(",", -1);
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < rawColumns.length; i++) {
            index.put(rawColumns[i].trim().toLowerCase(Locale.ROOT), i);
        }
        for (String required : REQUIRED_COLUMNS) {
            if (!index.containsKey(required)) {
                throw new BusinessRuleException(
                        "INVALID_SETTLEMENT_CSV",
                        "Missing required settlement CSV column: " + required);
            }
        }
        return index;
    }

    private static SettlementRecord parseRow(
            String line, int lineNumber, Map<String, Integer> headerIndex) {
        String[] cols = line.split(",", -1);
        String paymentRef = readRequired(cols, headerIndex, "payment_ref", lineNumber);
        String billerRef = readOptional(cols, headerIndex, "biller_reference");
        String amountStr = readRequired(cols, headerIndex, "amount", lineNumber);
        String currency =
                readRequired(cols, headerIndex, "currency", lineNumber).toUpperCase(Locale.ROOT);
        String statusStr =
                readRequired(cols, headerIndex, "status", lineNumber).toUpperCase(Locale.ROOT);
        String settledAtStr = readRequired(cols, headerIndex, "settled_at", lineNumber);

        BigDecimal amount;
        try {
            amount = new BigDecimal(amountStr);
            if (amount.signum() < 0) {
                throw new BusinessRuleException(
                        "INVALID_SETTLEMENT_CSV",
                        "Negative amount on line " + lineNumber + ": " + amountStr);
            }
        } catch (NumberFormatException ex) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV",
                    "Invalid amount on line " + lineNumber + ": " + amountStr);
        }

        SettlementStatus status;
        try {
            status = SettlementStatus.valueOf(statusStr);
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV",
                    "Invalid status on line " + lineNumber + ": " + statusStr);
        }

        Instant settledAt;
        try {
            settledAt = Instant.parse(settledAtStr);
        } catch (DateTimeParseException ex) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV",
                    "Invalid settled_at timestamp on line " + lineNumber + ": " + settledAtStr);
        }

        return new SettlementRecord(paymentRef, billerRef, amount, currency, status, settledAt);
    }

    private static String readRequired(
            String[] cols, Map<String, Integer> headerIndex, String column, int lineNumber) {
        String value = readOptional(cols, headerIndex, column);
        if (value == null || value.isBlank()) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV",
                    "Missing value for '" + column + "' on line " + lineNumber);
        }
        return value;
    }

    private static String readOptional(
            String[] cols, Map<String, Integer> headerIndex, String column) {
        Integer idx = headerIndex.get(column);
        if (idx == null || idx >= cols.length) {
            return null;
        }
        String trimmed = cols[idx].trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String stripBom(String value) {
        return value.startsWith("\uFEFF") ? value.substring(1) : value;
    }
}
