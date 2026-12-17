package com.paylink.fees.web;

import io.swagger.v3.oas.annotations.media.Schema;

/** One tiered fee bracket in an admin fee-rule request (FR-24). */
public record FeeTierRequest(
        @Schema(
                        description =
                                "Upper bill amount bound (inclusive); null for the unbounded tier",
                        example = "200.00",
                        nullable = true)
                String upTo,
        @Schema(description = "Fee charged for this bracket", example = "2.00") String fee) {}
