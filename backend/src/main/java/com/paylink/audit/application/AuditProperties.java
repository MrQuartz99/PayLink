package com.paylink.audit.application;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration properties for the {@code audit} module ({@code paylink.audit.*}). */
@Validated
@ConfigurationProperties(prefix = "paylink.audit")
public record AuditProperties(@Min(1) int maxPageSize) {}
