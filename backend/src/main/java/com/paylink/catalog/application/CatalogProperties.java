package com.paylink.catalog.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Placeholder configuration properties for the {@code catalog} module ({@code paylink.catalog.*}),
 * owned by Member A.
 */
@Validated
@ConfigurationProperties(prefix = "paylink.catalog")
public record CatalogProperties() {}
