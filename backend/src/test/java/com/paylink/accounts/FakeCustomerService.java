package com.paylink.accounts;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.NotFoundException;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link CustomerService}; the
 * owner (Member A) keeps it in sync.
 */
public class FakeCustomerService implements CustomerService {

    public static final UUID DEMO_CUSTOMER_ID =
            UUID.fromString("33333333-0000-4000-8000-000000000001");
    public static final UUID DEMO_CUSTOMER_WALLET_ID =
            UUID.fromString("33333333-0000-4000-8000-000000000101");

    private final Map<UUID, CustomerProfile> customers = new ConcurrentHashMap<>();

    public FakeCustomerService() {
        add(
                new CustomerProfile(
                        DEMO_CUSTOMER_ID,
                        "Nadia Hassan",
                        "01012345678",
                        VerificationLevel.BASIC,
                        null,
                        DEMO_CUSTOMER_WALLET_ID));
    }

    public void add(CustomerProfile profile) {
        customers.put(profile.id(), profile);
    }

    @Override
    public CustomerProfile profileOf(UUID customerId) {
        CustomerProfile profile = customers.get(customerId);
        if (profile == null) {
            throw new NotFoundException("CUSTOMER_NOT_FOUND", "Customer not found: " + customerId);
        }
        return profile;
    }

    @Override
    public void blockUntil(UUID customerId, Instant blockedUntil, String reason) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(blockedUntil, "blockedUntil must not be null");
        Objects.requireNonNull(reason, "reason must not be null");
        replaceBlockedUntil(customerId, blockedUntil);
    }

    @Override
    public CustomerProfile block(UUID customerId, String reason, String actor, String actorRole) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("REASON_REQUIRED", "A non-blank reason is required");
        }
        return replaceBlockedUntil(customerId, MANUAL_BLOCK_UNTIL);
    }

    @Override
    public CustomerProfile unblock(UUID customerId, String reason, String actor, String actorRole) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("REASON_REQUIRED", "A non-blank reason is required");
        }
        return replaceBlockedUntil(customerId, null);
    }

    private CustomerProfile replaceBlockedUntil(UUID customerId, Instant blockedUntil) {
        CustomerProfile updated =
                customers.computeIfPresent(
                        customerId,
                        (id, existing) ->
                                new CustomerProfile(
                                        existing.id(),
                                        existing.fullName(),
                                        existing.phone(),
                                        existing.level(),
                                        blockedUntil,
                                        existing.walletId()));
        if (updated == null) {
            throw new NotFoundException("CUSTOMER_NOT_FOUND", "Customer not found: " + customerId);
        }
        return updated;
    }
}
