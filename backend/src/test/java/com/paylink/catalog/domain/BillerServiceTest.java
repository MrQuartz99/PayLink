package com.paylink.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.catalog.BillerCategory;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BillerServiceTest {

    private static final UUID BILLER_ID = UUID.fromString("11111111-0000-4000-8000-000000000001");

    @Test
    void filtersOutDisabledServices() {
        BillerService activeService =
                new BillerService(
                        UUID.fromString("22222222-0000-4000-8000-000000000001"),
                        BILLER_ID,
                        "ELECTROCO",
                        "ELECTRICITY_BILL",
                        "Electricity Bill",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        true,
                        List.of());
        BillerService disabledService =
                new BillerService(
                        UUID.fromString("22222222-0000-4000-8000-000000000005"),
                        BILLER_ID,
                        "ELECTROCO",
                        "PREPAID_CARD",
                        "Prepaid Card Recharge",
                        Money.of("5.00"),
                        Money.of("10000.00"),
                        false,
                        List.of());

        Biller biller =
                new Biller(
                        BILLER_ID,
                        "ELECTROCO",
                        "ElectroCo",
                        BillerCategory.ELECTRICITY,
                        true,
                        List.of(activeService, disabledService));

        assertThat(biller.activeServices()).containsExactly(activeService);
    }

    @Test
    void validateRejectsMissingRequiredField() {
        BillerService service = electroCoService();

        assertThatThrownBy(() -> service.validate(Map.of()))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code")
                .isEqualTo("MISSING_INPUT_FIELD");
    }

    @Test
    void validateRejectsInvalidPattern() {
        BillerService service = electroCoService();

        assertThatThrownBy(() -> service.validate(Map.of("meter_number", "123")))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code")
                .isEqualTo("INVALID_INPUT_FIELD");
    }

    @Test
    void validateAcceptsMatchingInput() {
        BillerService service = electroCoService();

        service.validate(Map.of("meter_number", "12345678901"));
    }

    private BillerService electroCoService() {
        return new BillerService(
                UUID.fromString("22222222-0000-4000-8000-000000000001"),
                BILLER_ID,
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "Electricity Bill",
                Money.of("5.00"),
                Money.of("10000.00"),
                true,
                List.of(new InputField("meter_number", "Meter Number", "^[0-9]{11}$", true, 1)));
    }
}
