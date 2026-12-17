package com.paylink.fraud.web;

import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;

/** Effective global fraud limits returned by the admin limits endpoint (FR-24). */
public record FraudLimitsDto(
        @Schema(example = "5.00") Money singlePaymentMin,
        @Schema(example = "10000.00") Money singlePaymentMax,
        @Schema(example = "5000.00") Money dailyLimitBasic,
        @Schema(example = "30000.00") Money dailyLimitVerified,
        @Schema(example = "60") int velocityWindowSeconds,
        @Schema(example = "5") int velocityMaxPayments,
        @Schema(example = "10") int velocityBlockMinutes) {

    public static FraudLimitsDto from(FraudPolicy policy) {
        return new FraudLimitsDto(
                policy.singlePaymentMin(),
                policy.singlePaymentMax(),
                policy.dailyLimitBasic(),
                policy.dailyLimitVerified(),
                policy.velocityWindowSeconds(),
                policy.velocityMaxPayments(),
                policy.velocityBlockMinutes());
    }
}
