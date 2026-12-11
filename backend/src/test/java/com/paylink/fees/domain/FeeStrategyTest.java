package com.paylink.fees.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FeeStrategyTest {

    private static final UUID ELECTROCO_BILLER_ID =
            UUID.fromString("11111111-0000-4000-8000-000000000001");

    @Test
    void fixedStrategyReturnsConfiguredFixedFeeRegardlessOfAmount() {
        FeeStrategy strategy = new FixedFeeStrategy(Money.of("2.50"));

        assertThat(strategy.calculate(Money.of("50.00"))).isEqualTo(Money.of("2.50"));
        assertThat(strategy.calculate(Money.of("350.00"))).isEqualTo(Money.of("2.50"));
    }

    @Test
    void percentageStrategyAppliesMinimumFeeWhenCalculatedPercentageIsLower() {
        FeeStrategy strategy =
                new PercentageFeeStrategy(new BigDecimal("0.015"), Money.of("1.00"));

        Money fee = strategy.calculate(Money.of("50.00"));

        assertThat(fee).isEqualTo(Money.of("1.00"));
    }

    @Test
    void percentageStrategyUsesCalculatedRateAboveMinimumWithHalfUpRounding() {
        FeeStrategy strategy =
                new PercentageFeeStrategy(new BigDecimal("0.015"), Money.of("1.00"));

        assertThat(strategy.calculate(Money.of("200.00"))).isEqualTo(Money.of("3.00"));
        assertThat(strategy.calculate(Money.of("101.00"))).isEqualTo(Money.of("1.52"));
    }

    @Test
    void tieredStrategyChargesLowerFeeUpToBoundaryAndHigherFeeAboveBoundary() {
        FeeStrategy strategy =
                new TieredFeeStrategy(
                        List.of(
                                new FeeTier(Money.of("200.00"), Money.of("2.00")),
                                new FeeTier(null, Money.of("4.00"))));

        assertThat(strategy.calculate(Money.of("100.00"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("199.99"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("200.00"))).isEqualTo(Money.of("2.00"));
        assertThat(strategy.calculate(Money.of("200.01"))).isEqualTo(Money.of("4.00"));
        assertThat(strategy.calculate(Money.of("350.00"))).isEqualTo(Money.of("4.00"));
    }

    @Test
    void promotionStrategyWaivesFeeDuringActivePromotionPeriod() {
        Instant startsAt = Instant.parse("2026-12-01T00:00:00Z");
        Instant endsAt = Instant.parse("2026-12-31T23:59:59Z");
        Promotion promotion =
                new Promotion(UUID.randomUUID(), ELECTROCO_BILLER_ID, startsAt, endsAt);
        FeeStrategy baseStrategy = new FixedFeeStrategy(Money.of("2.50"));
        Money billAmount = Money.of("350.00");

        FeeStrategy duringPromo =
                new PromotionFeeStrategy(
                        promotion, baseStrategy, Instant.parse("2026-12-15T12:00:00Z"));
        FeeStrategy atStart = new PromotionFeeStrategy(promotion, baseStrategy, startsAt);
        FeeStrategy atEnd = new PromotionFeeStrategy(promotion, baseStrategy, endsAt);

        assertThat(duringPromo.calculate(billAmount)).isEqualTo(Money.zero());
        assertThat(atStart.calculate(billAmount)).isEqualTo(Money.zero());
        assertThat(atEnd.calculate(billAmount)).isEqualTo(Money.zero());
    }

    @Test
    void promotionStrategyFallsBackToBaseFeeOutsidePromotionPeriod() {
        Instant startsAt = Instant.parse("2026-12-01T00:00:00Z");
        Instant endsAt = Instant.parse("2026-12-31T23:59:59Z");
        Promotion promotion =
                new Promotion(UUID.randomUUID(), ELECTROCO_BILLER_ID, startsAt, endsAt);
        FeeStrategy baseStrategy = new FixedFeeStrategy(Money.of("2.50"));
        Money billAmount = Money.of("350.00");

        FeeStrategy beforePromo =
                new PromotionFeeStrategy(
                        promotion, baseStrategy, Instant.parse("2026-11-30T23:59:59Z"));
        FeeStrategy afterPromo =
                new PromotionFeeStrategy(
                        promotion, baseStrategy, Instant.parse("2027-01-01T00:00:00Z"));

        Money feeBefore = beforePromo.calculate(billAmount);
        Money feeAfter = afterPromo.calculate(billAmount);

        assertThat(feeBefore).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(feeBefore)).isEqualTo(Money.of("352.50"));
        assertThat(feeAfter).isEqualTo(Money.of("2.50"));
        assertThat(billAmount.add(feeAfter)).isEqualTo(Money.of("352.50"));
    }
}
