package com.paylink.fraud.application;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code fraud} module ({@code paylink.fraud.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.fraud")
public record FraudProperties(
        @NotNull @DecimalMin("0.01") BigDecimal singlePaymentMin,
        @NotNull @DecimalMin("0.01") BigDecimal singlePaymentMax,
        @NotNull @DecimalMin("0.01") BigDecimal dailyLimitBasic,
        @NotNull @DecimalMin("0.01") BigDecimal dailyLimitVerified,
        @NotNull Duration velocityWindow,
        @Min(1) int velocityMaxPayments,
        @NotNull Duration velocityBlock) {}
