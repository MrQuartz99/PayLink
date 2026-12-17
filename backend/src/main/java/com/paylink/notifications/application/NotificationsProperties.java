package com.paylink.notifications.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for the {@code notifications} module ({@code paylink.notifications.*}).
 */
@Validated
@ConfigurationProperties(prefix = "paylink.notifications")
public record NotificationsProperties(
        @Min(1) int maxAttempts,
        @NotNull Duration outboxPollInterval,
        @Min(1) int outboxBatchSize,
        @NotNull @Valid Broker broker,
        @Min(1) int inboxMaxPageSize) {

    /** RabbitMQ broker wiring and enable switch (disabled by default for local tests). */
    public record Broker(
            boolean enabled,
            @NotBlank String exchange,
            @NotBlank String queue,
            @NotBlank String routingKey) {}
}
