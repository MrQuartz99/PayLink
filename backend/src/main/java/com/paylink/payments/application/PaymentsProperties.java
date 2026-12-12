package com.paylink.payments.application;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code payments} module ({@code paylink.payments.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.payments")
public record PaymentsProperties(
        @NotNull Duration inquiryTtl,
        @NotEmpty List<@NotNull Duration> retryDelays,
        @NotNull UUID feeIncomeWalletId,
        @NotNull Duration velocityWindow,
        @Min(1) int maxPageSize) {}
