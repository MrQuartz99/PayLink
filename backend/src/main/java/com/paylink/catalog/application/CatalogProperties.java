package com.paylink.catalog.application;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for the {@code catalog} module ({@code paylink.catalog.*}), owned by
 * Member A.
 */
@Validated
@ConfigurationProperties(prefix = "paylink.catalog")
public record CatalogProperties(@Min(1) int maxPageSize) {}
