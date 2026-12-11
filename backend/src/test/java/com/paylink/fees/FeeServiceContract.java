package com.paylink.fees;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Shared contract test suite (Plan section 11) that both {@link FakeFeeService} and the real {@link
 * com.paylink.fees.application.FeeCalculationService} must pass.
 */
public abstract class FeeServiceContract {

    protected static final UUID ELECTRICITY_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");
    protected static final UUID WATER_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    protected static final UUID MOBILE_TOPUP_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");
    protected static final UUID INTERNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000004");

    protected static final Instant REGULAR_TIME = Instant.parse("2026-12-11T12:00:00Z");
    protected static final Instant PROMOTION_TIME = Instant.parse("2027-01-15T12:00:00Z");

    protected abstract FeeService feeService();

    @Test
    void quotesFixedFeeForElectricityAndWaterAndComputesTotal35250() {
        Money billAmount = Money.of("350.00");

        Money electricityFee = feeService().quote(ELECTRICITY_SERVICE_ID, billAmount, REGULAR_TIME);
        Money waterFee = feeService().quote(WATER_SERVICE_ID, billAmount, REGULAR_TIME);

        assertThat(electricityFee).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(electricityFee)).isEqualTo(Money.of("352.50"));
        assertThat(waterFee).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(waterFee)).isEqualTo(Money.of("352.50"));
    }

    @Test
    void quotesPercentageFeeWithMinimumForMobileTopUp() {
        Money smallAmount = Money.of("50.00");
        Money largeAmount = Money.of("200.00");

        Money smallFee = feeService().quote(MOBILE_TOPUP_SERVICE_ID, smallAmount, REGULAR_TIME);
        Money largeFee = feeService().quote(MOBILE_TOPUP_SERVICE_ID, largeAmount, REGULAR_TIME);

        assertThat(smallFee).isEqualTo(Money.of("1.00"));
        assertThat(smallAmount.add(smallFee)).isEqualTo(Money.of("51.00"));
        assertThat(largeFee).isEqualTo(Money.of("3.00"));
    }

    @Test
    void quotesTieredFeeWithTwoHundredBoundaryForInternetBill() {
        assertThat(feeService().quote(INTERNET_SERVICE_ID, Money.of("199.99"), REGULAR_TIME))
                .isEqualTo(Money.of("2.00"));
        assertThat(feeService().quote(INTERNET_SERVICE_ID, Money.of("200.00"), REGULAR_TIME))
                .isEqualTo(Money.of("2.00"));
        assertThat(feeService().quote(INTERNET_SERVICE_ID, Money.of("200.01"), REGULAR_TIME))
                .isEqualTo(Money.of("4.00"));
    }

    @Test
    void quotesZeroFeeDuringActivePromotionOnlyForPromotedBiller() {
        Money billAmount = Money.of("350.00");

        Money electroCoPromoFee =
                feeService().quote(ELECTRICITY_SERVICE_ID, billAmount, PROMOTION_TIME);
        Money aquaCoFeeDuringPromo =
                feeService().quote(WATER_SERVICE_ID, billAmount, PROMOTION_TIME);

        assertThat(electroCoPromoFee).isEqualTo(Money.zero());
        assertThat(billAmount.add(electroCoPromoFee)).isEqualTo(Money.of("350.00"));
        assertThat(aquaCoFeeDuringPromo).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(aquaCoFeeDuringPromo)).isEqualTo(Money.of("352.50"));
    }

    @Test
    void fallsBackToDefaultFixedFeeWhenServiceHasNoConfiguredRule() {
        Money fee = feeService().quote(UUID.randomUUID(), Money.of("350.00"), REGULAR_TIME);

        assertThat(fee).isEqualTo(Money.of("2.50"));
    }

    @Test
    void calculatesFortyPercentAgentCommission() {
        assertThat(feeService().commissionFor(Money.of("2.50"))).isEqualTo(Money.of("1.00"));
        assertThat(feeService().commissionFor(Money.of("1.00"))).isEqualTo(Money.of("0.40"));
        assertThat(feeService().commissionFor(Money.zero())).isEqualTo(Money.zero());
    }

    @Test
    void rejectsNegativeAmountsAndNegativeFees() {
        assertThatThrownBy(
                        () ->
                                feeService()
                                        .quote(
                                                ELECTRICITY_SERVICE_ID,
                                                Money.of("-1.00"),
                                                REGULAR_TIME))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> feeService().commissionFor(Money.of("-0.50")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
