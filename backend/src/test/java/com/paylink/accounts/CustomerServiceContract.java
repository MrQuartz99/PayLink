package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.NotFoundException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Contract every {@link CustomerService} implementation must satisfy (plan E15): the in-memory fake
 * and the real JPA service run the same tests, so payments/fraud behave identically against both.
 * Subclasses create customers through {@link #givenCustomer}, which returns the profile the service
 * is expected to report.
 */
abstract class CustomerServiceContract {

    protected abstract CustomerService service();

    protected abstract CustomerProfile givenCustomer(
            String fullName, VerificationLevel level, Instant blockedUntil);

    @Test
    void profileOfReturnsTheStoredCustomer() {
        Instant blockedUntil = Instant.parse("2026-12-11T10:00:00Z");
        CustomerProfile expected =
                givenCustomer("Contract Customer", VerificationLevel.VERIFIED, blockedUntil);

        assertThat(service().profileOf(expected.id())).isEqualTo(expected);
    }

    @Test
    void profileOfUnknownCustomerIsNotFound() {
        assertThatThrownBy(() -> service().profileOf(UUID.randomUUID()))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("CUSTOMER_NOT_FOUND"));
    }
}
