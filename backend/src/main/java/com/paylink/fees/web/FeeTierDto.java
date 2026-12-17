package com.paylink.fees.web;

import com.paylink.fees.domain.FeeTier;
import com.paylink.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;

/** Response representation of a tiered fee bracket (FR-24). */
public record FeeTierDto(
        @Schema(
                        description = "Inclusive upper bound, or null for the unbounded tier",
                        example = "200.00")
                Money upTo,
        @Schema(description = "Fee charged for this bracket", example = "2.00") Money fee) {

    public static FeeTierDto from(FeeTier tier) {
        return new FeeTierDto(tier.upTo(), tier.fee());
    }
}
