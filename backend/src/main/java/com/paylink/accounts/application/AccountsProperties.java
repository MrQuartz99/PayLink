package com.paylink.accounts.application;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code accounts} module ({@code paylink.accounts.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.accounts")
public record AccountsProperties(
        @NotNull @DecimalMin("0.01") BigDecimal topUpMin,
        @NotNull @DecimalMin("0.01") BigDecimal topUpMax) {}
