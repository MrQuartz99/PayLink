package com.paylink.fees.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Request body for creating or updating a fee rule (FR-24). */
public record FeeRuleRequest(
        @Schema(
                        description = "Catalog service id the rule applies to",
                        example = "22222222-0000-4000-8000-000000000001")
                @NotNull
                UUID serviceId,
        @Schema(
                        description = "Fee rule strategy",
                        example = "FIXED",
                        allowableValues = {"FIXED", "PERCENTAGE", "TIERED"})
                @NotBlank
                String type,
        @Schema(
                        description = "Fixed fee amount for FIXED rules (EGP decimal string)",
                        example = "2.50",
                        nullable = true)
                String fixedAmount,
        @Schema(
                        description = "Fractional rate in [0,1] for PERCENTAGE rules",
                        example = "0.015",
                        nullable = true)
                String percentageRate,
        @Schema(
                        description = "Minimum fee floor for PERCENTAGE rules",
                        example = "1.00",
                        nullable = true)
                String minFee,
        @Schema(
                        description = "Brackets for TIERED rules, at most one with null upTo",
                        nullable = true)
                List<FeeTierRequest> tiers,
        @Schema(
                        description = "Whether the rule is active (defaults to true)",
                        example = "true",
                        nullable = true)
                Boolean active,
        @Schema(
                        description = "Optional reason recorded in the audit log",
                        example = "Adjust Electricity Bill fee for Q1",
                        maxLength = 200,
                        nullable = true)
                @Size(max = 200)
                String reason) {}
