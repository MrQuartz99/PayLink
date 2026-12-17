package com.paylink.reconciliation.application;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for the {@code reconciliation} module ({@code
 * paylink.reconciliation.*}).
 */
@Validated
@ConfigurationProperties(prefix = "paylink.reconciliation")
public record ReconciliationProperties(@NotBlank String cron, String settlementDir) {}
