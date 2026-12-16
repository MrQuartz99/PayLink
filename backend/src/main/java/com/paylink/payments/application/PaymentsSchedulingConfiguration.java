package com.paylink.payments.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables Spring scheduling for the {@code payments} retry worker. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "paylink.payments.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class PaymentsSchedulingConfiguration {}
