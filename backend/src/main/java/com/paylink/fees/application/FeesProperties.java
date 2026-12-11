package com.paylink.fees.application;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code fees} module ({@code paylink.fees.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.fees")
public record FeesProperties(
        @NotNull @DecimalMin("0.00") @DecimalMax("1.00") BigDecimal agentCommissionRate,
        @NotNull @DecimalMin("0.00") BigDecimal defaultFixedFee) {}
