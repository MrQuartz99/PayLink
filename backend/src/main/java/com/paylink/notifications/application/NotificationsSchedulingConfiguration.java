package com.paylink.notifications.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables Spring scheduling for the {@code notifications} outbox relay. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "paylink.notifications.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class NotificationsSchedulingConfiguration {}
