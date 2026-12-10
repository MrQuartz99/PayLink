package com.paylink.accounts;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Runs the {@link CustomerService} contract against the in-memory fake (plain unit test). */
class FakeCustomerServiceContractTest extends CustomerServiceContract {

    private FakeCustomerService fake;

    @BeforeEach
    void createFake() {
        fake = new FakeCustomerService();
    }

    @Override
    protected CustomerService service() {
        return fake;
    }

    @Override
    protected CustomerProfile givenCustomer(
            String fullName, VerificationLevel level, Instant blockedUntil) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        CustomerProfile profile =
                new CustomerProfile(
                        UUID.randomUUID(),
                        fullName,
                        "01" + suffix,
                        level,
                        blockedUntil,
                        UUID.randomUUID());
        fake.add(profile);
        return profile;
    }
}
