package com.paylink.accounts;

import java.time.Instant;
import java.util.UUID;

/** Public API for looking up and managing customer profiles (needed by payments and fraud). */
public interface CustomerService {

    CustomerProfile profileOf(UUID customerId);

    /**
     * Temporarily blocks a customer until {@code blockedUntil} (e.g. FR-19 velocity limit) and
     * records an audit entry.
     */
    void blockUntil(UUID customerId, Instant blockedUntil, String reason);
}
