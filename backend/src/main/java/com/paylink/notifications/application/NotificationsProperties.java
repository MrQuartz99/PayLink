package com.paylink.notifications.application;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for the {@code notifications} module ({@code paylink.notifications.*}).
 */
@Validated
@ConfigurationProperties(prefix = "paylink.notifications")
public record NotificationsProperties(@Min(1) int maxAttempts) {}
