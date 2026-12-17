package com.paylink.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.reconciliation.application.SettlementCsvParser;
import com.paylink.reconciliation.domain.SettlementRecord;
import com.paylink.reconciliation.domain.SettlementStatus;
import com.paylink.shared.BusinessRuleException;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SettlementCsvParserTest {

    private final SettlementCsvParser parser = new SettlementCsvParser();

    @Test
    void parsesAllFourBillerCsvFormatsUniformly() {
        String[] subscriberColumns = {
            "meter_number", "account_number", "phone_number", "subscriber_id"
        };
        for (String subscriberCol : subscriberColumns) {
            String csv =
                    "payment_ref,biller_reference,"
                            + subscriberCol
                            + ",amount,currency,status,settled_at\n"
                            + "PAY-20261208-0001,TXN-100,SUB-999,350.00,EGP,SETTLED,2026-12-08T10:15:02Z\n"
                            + "PAY-20261208-0002,TXN-101,SUB-888,120.50,EGP,FAILED,2026-12-08T11:00:00Z\n";

            List<SettlementRecord> records =
                    parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

            assertThat(records).hasSize(2);
            assertThat(records.get(0))
                    .isEqualTo(
                            new SettlementRecord(
                                    "PAY-20261208-0001",
                                    "TXN-100",
                                    new BigDecimal("350.00"),
                                    "EGP",
                                    SettlementStatus.SETTLED,
                                    Instant.parse("2026-12-08T10:15:02Z")));
            assertThat(records.get(1).status()).isEqualTo(SettlementStatus.FAILED);
        }
    }

    @Test
    void stripsUtf8BomAndSkipsBlankLines() {
        String csv =
                "\uFEFFpayment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "\n"
                        + "PAY-1,ELC-1,123,50.00,EGP,SETTLED,2026-12-08T10:15:02Z\n"
                        + "   \n";

        List<SettlementRecord> records =
                parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(records).hasSize(1);
        assertThat(records.get(0).paymentRef()).isEqualTo("PAY-1");
    }

    @Test
    void rejectsMissingRequiredHeader() {
        String csv =
                "payment_ref,biller_reference,amount,currency,settled_at\n"
                        + "PAY-1,ELC-1,50.00,EGP,2026-12-08T10:15:02Z\n";

        assertThatThrownBy(
                        () ->
                                parser.parse(
                                        new ByteArrayInputStream(
                                                csv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status");
    }

    @Test
    void rejectsNegativeAmount() {
        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-1,ELC-1,123,-10.00,EGP,SETTLED,2026-12-08T10:15:02Z\n";

        assertThatThrownBy(
                        () ->
                                parser.parse(
                                        new ByteArrayInputStream(
                                                csv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Negative amount");
    }
}
