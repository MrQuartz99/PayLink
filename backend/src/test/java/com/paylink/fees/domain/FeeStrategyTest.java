package com.paylink.fees.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FeeStrategyTest {

    private static final UUID ELECTROCO_BILLER_ID =
            UUID.fromString("11111111-0000-4000-8000-000000000001");
    private static final Instant PROMO_START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant PROMO_END = Instant.parse("2026-12-31T23:59:59Z");
    private static final FeeStrategy FIXED_TWO_FIFTY = new FixedFeeStrategy(Money.of("2.50"));

    @Test
    void fixedStrategyReturnsConfiguredFixedFeeRegardlessOfAmount() {
        assertThat(FIXED_TWO_FIFTY.calculate(Money.of("50.00"))).isEqualTo(Money.of("2.50"));
        assertThat(FIXED_TWO_FIFTY.calculate(Money.of("350.00"))).isEqualTo(Money.of("2.50"));
    }

    @Test
    void percentageStrategyAppliesMinimumFeeWhenCalculatedPercentageIsLower() {
        FeeStrategy strategy = new PercentageFeeStrategy(new BigDecimal("0.015"), Money.of("1.00"));

        Money fee = strategy.calculate(Money.of("50.00"));

        assertThat(fee).isEqualTo(Money.of("1.00"));
    }

    @Test
    void percentageStrategyUsesCalculatedRateAboveMinimumWithHalfUpRounding() {
        FeeStrategy strategy = new PercentageFeeStrategy(new BigDecimal("0.015"), Money.of("1.00"));

        assertThat(strategy.calculate(Money.of("200.00"))).isEqualTo(Money.of("3.00"));
        assertThat(strategy.calculate(Money.of("101.00"))).isEqualTo(Money.of("1.52"));
    }

    @Test
    void tieredStrategyChargesLowerFeeUpToBoundaryAndHigherFeeAboveBoundary() {
        FeeStrategy strategy = netCoTieredStrategy();

        assertThat(strategy.calculate(Money.of("100.00"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("199.99"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("200.00"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("200.01"))).isEqualTo(Money.of("4.00"));
        assertThat(strategy.calculate(Money.of("350.00"))).isEqualTo(Money.of("4.00"));
    }

    @Test
    void tieredStrategySortsUnorderedTiersByAscendingUpperBound() {
        FeeStrategy strategy =
                new TieredFeeStrategy(
                        List.of(
                                new FeeTier(null, Money.of("4.00")),
                                new FeeTier(Money.of("200.00"), Money.of("2.00"))));

        assertThat(strategy.calculate(Money.of("150.00"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("250.00"))).isEqualTo(Money.of("4.00"));
    }

    @Test
    void tieredStrategyThrowsWhenNoTierCoversAmount() {
        FeeStrategy boundedOnly =
                new TieredFeeStrategy(List.of(new FeeTier(Money.of("200.00"), Money.of("2.00"))));

        assertThatThrownBy(() -> boundedOnly.calculate(Money.of("200.01")))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code")
                .isEqualTo("FEE_TIER_NOT_FOUND");
    }

    @Test
    void promotionStrategyWaivesFeeDuringActivePromotionPeriod() {
        Promotion promotion = activePromotion();
        Money billAmount = Money.of("350.00");

        FeeStrategy duringPromo =
                new PromotionFeeStrategy(
                        promotion, FIXED_TWO_FIFTY, Instant.parse("2026-12-15T12:00:00Z"));
        FeeStrategy atStart = new PromotionFeeStrategy(promotion, FIXED_TWO_FIFTY, PROMO_START);
        FeeStrategy atEnd = new PromotionFeeStrategy(promotion, FIXED_TWO_FIFTY, PROMO_END);

        assertThat(duringPromo.calculate(billAmount)).isEqualTo(Money.zero());
        assertThat(atStart.calculate(billAmount)).isEqualTo(Money.zero());
        assertThat(atEnd.calculate(billAmount)).isEqualTo(Money.zero());
    }

    @Test
    void promotionStrategyFallsBackToBaseFeeOutsidePromotionPeriodOrWhenDisabled() {
        Promotion activePromo = activePromotion();
        Promotion disabledPromo =
                new Promotion(
                        UUID.randomUUID(),
                        ELECTROCO_BILLER_ID,
                        "Disabled Promo",
                        PROMO_START,
                        PROMO_END,
                        false);
        Money billAmount = Money.of("350.00");

        FeeStrategy beforePromo =
                new PromotionFeeStrategy(
                        activePromo, FIXED_TWO_FIFTY, Instant.parse("2026-11-30T23:59:59Z"));
        FeeStrategy afterPromo =
                new PromotionFeeStrategy(
                        activePromo, FIXED_TWO_FIFTY, Instant.parse("2027-01-01T00:00:00Z"));
        FeeStrategy inactivePromo =
                new PromotionFeeStrategy(
                        disabledPromo, FIXED_TWO_FIFTY, Instant.parse("2026-12-15T12:00:00Z"));

        Money feeBefore = beforePromo.calculate(billAmount);
        Money feeAfter = afterPromo.calculate(billAmount);
        Money feeInactive = inactivePromo.calculate(billAmount);

        assertThat(feeBefore).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(feeBefore)).isEqualTo(Money.of("352.50"));
        assertThat(feeAfter).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(feeAfter)).isEqualTo(Money.of("352.50"));
        assertThat(feeInactive).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(feeInactive)).isEqualTo(Money.of("352.50"));
    }

    @Test
    void strategiesRejectNullAndNegativeBillAmounts() {
        Promotion activePromo = activePromotion();
        List<FeeStrategy> strategies =
                List.of(
                        FIXED_TWO_FIFTY,
                        new PercentageFeeStrategy(new BigDecimal("0.015"), Money.of("1.00")),
                        netCoTieredStrategy(),
                        new PromotionFeeStrategy(
                                activePromo,
                                FIXED_TWO_FIFTY,
                                Instant.parse("2026-12-15T12:00:00Z")));

        for (FeeStrategy strategy : strategies) {
            assertThatThrownBy(() -> strategy.calculate(null))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> strategy.calculate(Money.of("-1.00")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void strategyConstructorsRejectInvalidConfiguration() {
        assertThatThrownBy(() -> new FixedFeeStrategy(Money.of("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> new PercentageFeeStrategy(new BigDecimal("-0.01"), Money.of("1.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> new PercentageFeeStrategy(new BigDecimal("1.01"), Money.of("1.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> new PercentageFeeStrategy(new BigDecimal("0.015"), Money.of("-1.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FeeTier(Money.zero(), Money.of("2.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TieredFeeStrategy(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new TieredFeeStrategy(
                                        List.of(
                                                new FeeTier(Money.of("200.00"), Money.of("2.00")),
                                                new FeeTier(Money.of("200.00"), Money.of("3.00")))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new TieredFeeStrategy(
                                        List.of(
                                                new FeeTier(null, Money.of("2.00")),
                                                new FeeTier(null, Money.of("4.00")))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                new Promotion(
                                        UUID.randomUUID(),
                                        ELECTROCO_BILLER_ID,
                                        PROMO_END,
                                        PROMO_START))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static TieredFeeStrategy netCoTieredStrategy() {
        return new TieredFeeStrategy(
                List.of(
                        new FeeTier(Money.of("200.00"), Money.of("2.00")),
                        new FeeTier(null, Money.of("4.00"))));
    }

    private static Promotion activePromotion() {
        return new Promotion(UUID.randomUUID(), ELECTROCO_BILLER_ID, PROMO_START, PROMO_END);
    }
}
