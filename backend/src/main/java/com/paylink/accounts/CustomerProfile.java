package com.paylink.accounts;

import java.time.Instant;
import java.util.UUID;

/** Public API DTO exposing customer verification tier, block state, and wallet reference. */
public record CustomerProfile(
        UUID id,
        String fullName,
        String phone,
        VerificationLevel level,
        Instant blockedUntil,
        UUID walletId) {}
