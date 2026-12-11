package com.paylink.fees.domain;

import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Domain aggregate (plain Java, no framework annotations) representing a configured fee rule for a
 * service and converting it into the corresponding {@link FeeStrategy}.
 */
public record FeeRule(
        UUID id,
        UUID serviceId,
        FeeType type,
        Money fixedAmount,
        BigDecimal percentage,
        Money minimumFee,
        boolean active,
        List<FeeTier> tiers) {

    public FeeRule {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(serviceId, "serviceId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        tiers = tiers == null ? List.of() : List.copyOf(tiers);
        validateTypeFields(type, fixedAmount, percentage, minimumFee, tiers);
    }

    /** Builds the concrete {@link FeeStrategy} matching this rule's {@link FeeType}. */
    public FeeStrategy toStrategy() {
        return switch (type) {
            case FIXED -> new FixedFeeStrategy(fixedAmount);
            case PERCENTAGE -> new PercentageFeeStrategy(percentage, minimumFee);
            case TIERED -> new TieredFeeStrategy(tiers);
        };
    }

    private static void validateTypeFields(
            FeeType type,
            Money fixedAmount,
            BigDecimal percentage,
            Money minimumFee,
            List<FeeTier> tiers) {
        switch (type) {
            case FIXED -> FeeValidations.requireNonNegative(fixedAmount, "Fixed fee");
            case PERCENTAGE -> {
                Objects.requireNonNull(percentage, "percentage must not be null");
                FeeValidations.requireNonNegative(minimumFee, "Minimum fee");
            }
            case TIERED -> {
                if (tiers.isEmpty()) {
                    throw new IllegalArgumentException("Tiered rule requires at least one tier");
                }
            }
        }
    }
}
