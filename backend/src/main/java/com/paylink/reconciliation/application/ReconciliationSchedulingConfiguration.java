package com.paylink.reconciliation.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables Spring scheduling for the {@code reconciliation} nightly job. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "paylink.reconciliation.scheduling.enabled",
        havingValue = "true",
        matchIfMissing = true)
public class ReconciliationSchedulingConfiguration {}
