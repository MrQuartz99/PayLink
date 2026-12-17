package com.paylink.fraud.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Request body for updating global fraud limits at runtime (FR-24). */
public record UpdateLimitsRequest(
        @Schema(
                        description = "Minimum single payment amount (EGP decimal string)",
                        example = "5.00")
                String singlePaymentMin,
        @Schema(
                        description = "Maximum single payment amount (EGP decimal string)",
                        example = "10000.00")
                String singlePaymentMax,
        @Schema(description = "Daily payment limit for BASIC customers", example = "5000.00")
                String dailyLimitBasic,
        @Schema(description = "Daily payment limit for VERIFIED customers", example = "30000.00")
                String dailyLimitVerified,
        @Schema(description = "Velocity counting window in seconds", example = "60")
                Integer velocityWindowSeconds,
        @Schema(description = "Maximum payments allowed inside the velocity window", example = "5")
                Integer velocityMaxPayments,
        @Schema(
                        description = "Temporary block duration in minutes on velocity breach",
                        example = "10")
                Integer velocityBlockMinutes,
        @Schema(
                        description = "Optional reason recorded in the audit log",
                        example = "Regulatory daily limit update",
                        maxLength = 200,
                        nullable = true)
                @Size(max = 200)
                String reason) {}
