package com.paylink.accounts;

import java.time.Instant;
import java.util.UUID;

/** Public API for looking up and managing customer profiles (needed by payments and fraud). */
public interface CustomerService {

    /**
     * Sentinel {@code blocked_until} value used to represent an indefinite manual block (FR-21). It
     * is a valid PostgreSQL {@code TIMESTAMPTZ} (unlike {@link Instant#MAX}) and is far enough in
     * the future that every existing block check ({@code blockedUntil > now}) keeps rejecting the
     * account until support explicitly unblocks it.
     */
    Instant MANUAL_BLOCK_UNTIL = Instant.parse("9999-12-31T23:59:59Z");

    CustomerProfile profileOf(UUID customerId);

    /**
     * Temporarily blocks a customer until {@code blockedUntil} (e.g. FR-19 velocity limit) and
     * records an audit entry.
     */
    void blockUntil(UUID customerId, Instant blockedUntil, String reason);

    /**
     * Indefinitely blocks a customer (FR-21), records an audit entry for {@code actor} and returns
     * the updated profile. Throws {@link com.paylink.shared.NotFoundException} ({@code
     * CUSTOMER_NOT_FOUND}) when the customer does not exist.
     */
    CustomerProfile block(UUID customerId, String reason, String actor, String actorRole);

    /**
     * Lifts a block from a customer (FR-21), records an audit entry for {@code actor} and returns
     * the updated profile. Throws {@link com.paylink.shared.NotFoundException} ({@code
     * CUSTOMER_NOT_FOUND}) when the customer does not exist.
     */
    CustomerProfile unblock(UUID customerId, String reason, String actor, String actorRole);
}
