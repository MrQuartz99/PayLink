package com.paylink.accounts;

import com.paylink.shared.NotFoundException;
import java.util.Map;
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
}
