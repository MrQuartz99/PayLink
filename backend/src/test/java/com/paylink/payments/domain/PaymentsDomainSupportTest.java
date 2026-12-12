package com.paylink.payments.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.catalog.InputFieldInfo;
import com.paylink.catalog.ServiceInfo;
import com.paylink.payments.PayCommand;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentsDomainSupportTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    @Test
    void billInquiryValidatesAmountsAndExpiry() {
        BillInquiry inquiry =
                new BillInquiry(
                        UUID.randomUUID(),
                        "INQ-1",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "ELECTROCO",
                        "1234567890",
                        "Nadia Hassan",
                        Map.of("meter_number", "1234567890"),
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        NOW.plusSeconds(900),
                        NOW);

        assertThat(inquiry.isExpired(NOW.plusSeconds(899))).isFalse();
        assertThat(inquiry.isExpired(NOW.plusSeconds(900))).isTrue();

        assertThatThrownBy(
                        () ->
                                new BillInquiry(
                                        UUID.randomUUID(),
                                        "INQ-BAD",
                                        UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        "ELECTROCO",
                                        "1234567890",
                                        "Nadia",
                                        Map.of(),
                                        Money.of("350.00"),
                                        Money.of("2.50"),
                                        Money.of("355.00"),
                                        NOW.plusSeconds(900),
                                        NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void paymentRequestHasherIsDeterministicAndSensitiveToChanges() {
        UUID inq1 = UUID.randomUUID();
        UUID inq2 = UUID.randomUUID();
        UUID cust = UUID.randomUUID();

        String h1 = PaymentRequestHasher.hash(new PayCommand(inq1, cust, null));
        String h1Repeat = PaymentRequestHasher.hash(new PayCommand(inq1, cust, null));
        String h2 = PaymentRequestHasher.hash(new PayCommand(inq2, cust, null));

        assertThat(h1).hasSize(64).isEqualTo(h1Repeat).isNotEqualTo(h2);

        IdempotencyRecord record =
                new IdempotencyRecord(UUID.randomUUID(), "K1", h1, UUID.randomUUID(), NOW);
        assertThat(record.matchesHash(h1Repeat)).isTrue();
        assertThat(record.matchesHash(h2)).isFalse();
    }

    @Test
    void inputValidatorChecksDisabledServiceRequiredFieldsPatternAndAmountBounds() {
        ServiceInfo activeService =
                new ServiceInfo(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "ELECTROCO",
                        "ELEC_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        true,
                        true,
                        List.of(
                                new InputFieldInfo(
                                        "meter_number", "Meter Number", "^[0-9]{10}$", true)));

        assertThat(
                        InputValidator.validateServiceAndInputs(
                                activeService, Map.of("meter_number", "1234567890")))
                .isEqualTo("1234567890");

        assertThatThrownBy(() -> InputValidator.validateServiceAndInputs(activeService, Map.of()))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SERVICE_INPUT");

        assertThatThrownBy(
                        () ->
                                InputValidator.validateServiceAndInputs(
                                        activeService, Map.of("meter_number", "ABC")))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SERVICE_INPUT");

        ServiceInfo disabledService =
                new ServiceInfo(
                        activeService.id(),
                        activeService.billerId(),
                        activeService.billerCode(),
                        activeService.code(),
                        activeService.name(),
                        activeService.minAmount(),
                        activeService.maxAmount(),
                        false,
                        true,
                        activeService.inputFields());

        assertThatThrownBy(
                        () ->
                                InputValidator.validateServiceAndInputs(
                                        disabledService, Map.of("meter_number", "1234567890")))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "SERVICE_DISABLED");

        InputValidator.validateAmountBounds(activeService, Money.of("350.00"));

        assertThatThrownBy(
                        () -> InputValidator.validateAmountBounds(activeService, Money.of("4.99")))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "AMOUNT_OUT_OF_RANGE");

        assertThatThrownBy(
                        () ->
                                InputValidator.validateAmountBounds(
                                        activeService, Money.of("10000.01")))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "AMOUNT_OUT_OF_RANGE");
    }
}
