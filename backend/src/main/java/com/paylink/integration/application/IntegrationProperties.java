package com.paylink.integration.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Configuration for biller endpoints, callback authentication and isolated call workers. */
@Validated
@ConfigurationProperties(prefix = "paylink.integration")
public record IntegrationProperties(
        @NotNull Duration billerTimeout,
        @NotNull @Valid Executor executor,
        @NotEmpty Map<String, @Valid BillerEndpoint> billers) {

    public record Executor(
            @Min(1) int corePoolSize, @Min(1) int maxPoolSize, @NotNull Duration keepAlive) {
        public Executor {
            Objects.requireNonNull(keepAlive, "executor.keep-alive is required");
            if (corePoolSize > maxPoolSize) {
                throw new IllegalArgumentException(
                        "executor.core-pool-size cannot exceed executor.max-pool-size");
            }
            if (keepAlive.isNegative()) {
                throw new IllegalArgumentException("executor.keep-alive cannot be negative");
            }
        }
    }

    public record BillerEndpoint(
            @NotBlank String baseUrl,
            String callbackSecret,
            String callbackUrl,
            Duration callbackTimestampWindow) {}

    public BillerEndpoint biller(String code) {
        BillerEndpoint endpoint = billers.get(code.toLowerCase(Locale.ROOT));
        if (endpoint == null) {
            throw new IllegalArgumentException("Missing integration configuration for " + code);
        }
        return endpoint;
    }
}
