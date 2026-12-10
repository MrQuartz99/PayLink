package com.paylink.accounts.application;

import com.paylink.accounts.VerificationLevel;
import java.time.Instant;
import java.util.UUID;

/** Admin view of a customer (FR-2), before web-layer mapping. */
public record CustomerSummaryInfo(
        UUID id,
        String fullName,
        String phone,
        String email,
        VerificationLevel level,
        Instant blockedUntil,
        Instant createdAt) {}
