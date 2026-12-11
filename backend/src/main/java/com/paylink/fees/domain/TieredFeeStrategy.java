package com.paylink.fees.domain;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Tiered fee strategy selecting the fee of the lowest matching {@link FeeTier} ordered by ascending
 * {@code upTo} boundary, with any unbounded ({@code null}) tier evaluated last.
 */
public record TieredFeeStrategy(List<FeeTier> tiers) implements FeeStrategy {

    private static final Comparator<FeeTier> TIER_ORDER =
            Comparator.comparing(FeeTier::upTo, Comparator.nullsLast(Comparator.naturalOrder()));

    public TieredFeeStrategy {
        Objects.requireNonNull(tiers, "tiers must not be null");
        if (tiers.isEmpty()) {
            throw new IllegalArgumentException("Tiered fee strategy requires at least one tier");
        }
        validateUniqueBounds(tiers);
        tiers = tiers.stream().sorted(TIER_ORDER).toList();
    }

    @Override
    public Money calculate(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.isNegative()) {
            throw new IllegalArgumentException("Bill amount must not be negative");
        }
        for (FeeTier tier : tiers) {
            if (tier.matches(amount)) {
                return tier.fee();
            }
        }
        throw new BusinessRuleException(
                "FEE_TIER_NOT_FOUND", "No fee tier covers amount: " + amount);
    }

    private static void validateUniqueBounds(List<FeeTier> tiers) {
        Set<Money> seenBounds = new HashSet<>();
        boolean hasUnbounded = false;
        for (FeeTier tier : tiers) {
            Objects.requireNonNull(tier, "tier must not be null");
            if (tier.upTo() == null) {
                if (hasUnbounded) {
                    throw new IllegalArgumentException("At most one unbounded fee tier is allowed");
                }
                hasUnbounded = true;
            } else if (!seenBounds.add(tier.upTo())) {
                throw new IllegalArgumentException(
                        "Duplicate fee tier upper bound: " + tier.upTo());
            }
        }
    }
}
