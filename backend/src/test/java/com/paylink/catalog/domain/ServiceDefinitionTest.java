package com.paylink.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * TDD tests for the catalog write rules (plan F8, AGENTS.md section 3): written first, red against
 * the skeleton, then made green. Every violation must be a {@code BusinessRuleException} with code
 * {@code INVALID_SERVICE_DEFINITION} and a message naming the offending field.
 */
class ServiceDefinitionTest {

    private static ServiceDefinition.Field meterField() {
        return new ServiceDefinition.Field("meter_number", "Meter Number", "^[0-9]{11}$", true);
    }

    private static void assertInvalid(Runnable action, String messageFragment) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> {
                            assertThat(e.code()).isEqualTo("INVALID_SERVICE_DEFINITION");
                            assertThat(e.getMessage()).contains(messageFragment);
                        });
    }

    @Test
    void validDefinitionIsAcceptedAndKeepsItsValues() {
        ServiceDefinition definition =
                ServiceDefinition.define(
                        "ELECTRICITY_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        List.of(meterField()));

        assertThat(definition.code()).isEqualTo("ELECTRICITY_BILL");
        assertThat(definition.name()).isEqualTo("Electricity Bill");
        assertThat(definition.minAmount()).isEqualTo(Money.of("5.00"));
        assertThat(definition.maxAmount()).isEqualTo(Money.of("10000.00"));
        assertThat(definition.inputFields()).containsExactly(meterField());
    }

    @Test
    void maxEqualToMinIsAllowed() {
        ServiceDefinition definition =
                ServiceDefinition.define(
                        "FIXED_BILL",
                        "Fixed Bill",
                        Money.of("10.00"),
                        Money.of("10.00"),
                        List.of());

        assertThat(definition.maxAmount()).isEqualTo(Money.of("10.00"));
    }

    @Test
    void zeroMinIsRejected() {
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("0.00"),
                                Money.of("10000.00"),
                                List.of(meterField())),
                "minAmount");
    }

    @Test
    void negativeMinIsRejected() {
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("-1.00"),
                                Money.of("10000.00"),
                                List.of(meterField())),
                "minAmount");
    }

    @Test
    void maxBelowMinIsRejected() {
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("100.00"),
                                Money.of("99.99"),
                                List.of(meterField())),
                "maxAmount");
    }

    @Test
    void duplicateFieldNamesAreRejected() {
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        meterField(),
                                        new ServiceDefinition.Field(
                                                "meter_number",
                                                "Meter Number Again",
                                                "^[0-9]{11}$",
                                                false))),
                "meter_number");
    }

    @Test
    void badlyFormattedFieldNamesAreRejected() {
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new ServiceDefinition.Field(
                                                "MeterNumber", "Meter", null, true))),
                "MeterNumber");
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(new ServiceDefinition.Field("x", "X", null, true))),
                "x");
    }

    @Test
    void patternThatDoesNotCompileIsRejected() {
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new ServiceDefinition.Field(
                                                "meter_number", "Meter Number", "[0-9{", true))),
                "meter_number");
    }

    @Test
    void withAmountsRevalidatesThePair() {
        ServiceDefinition definition =
                ServiceDefinition.define(
                        "ELECTRICITY_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        List.of(meterField()));

        assertInvalid(
                () -> definition.withAmounts(Money.of("6000.00"), Money.of("5000.00")),
                "maxAmount");
        assertInvalid(
                () -> definition.withAmounts(Money.of("0.00"), Money.of("5000.00")), "minAmount");

        ServiceDefinition updated = definition.withAmounts(Money.of("10.00"), Money.of("10.00"));
        assertThat(updated.minAmount()).isEqualTo(Money.of("10.00"));
        assertThat(updated.maxAmount()).isEqualTo(Money.of("10.00"));
        // The original is unchanged (immutable rule object).
        assertThat(definition.minAmount()).isEqualTo(Money.of("5.00"));
    }

    @Test
    void withInputFieldsRevalidatesTheList() {
        ServiceDefinition definition =
                ServiceDefinition.define(
                        "ELECTRICITY_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        List.of(meterField()));

        assertInvalid(
                () -> definition.withInputFields(List.of(meterField(), meterField())),
                "meter_number");

        ServiceDefinition updated =
                definition.withInputFields(
                        List.of(
                                new ServiceDefinition.Field(
                                        "account_number", "Account", "^[0-9]{9}$", true)));
        assertThat(updated.inputFields())
                .extracting(ServiceDefinition.Field::name)
                .containsExactly("account_number");
        assertThat(definition.inputFields()).containsExactly(meterField());
    }

    @Test
    void withNameReturnsCopyWithNewName() {
        ServiceDefinition definition =
                ServiceDefinition.define(
                        "ELECTRICITY_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        List.of(meterField()));

        ServiceDefinition renamed = definition.withName("Electricity Bill EG");

        assertThat(renamed.name()).isEqualTo("Electricity Bill EG");
        assertThat(renamed.code()).isEqualTo("ELECTRICITY_BILL");
        assertThat(definition.name()).isEqualTo("Electricity Bill");
    }

    @Test
    void blankOrTooShortAfterTrimmingNamesAreRejected() {
        // "@Size(min = 2)" on the raw string passes all of these; the trimmed length is what
        // must count, so a spaces-only name cannot be saved as "".
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "  ",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(meterField())),
                "name");
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                " a ",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(meterField())),
                "name");
        assertInvalid(
                () ->
                        ServiceDefinition.define(
                                "ELECTRICITY_BILL",
                                "",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(meterField())),
                "name");

        ServiceDefinition definition =
                ServiceDefinition.define(
                        "ELECTRICITY_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        List.of(meterField()));
        assertInvalid(() -> definition.withName("  "), "name");
        assertInvalid(() -> definition.withName(" x"), "name");
    }
}
