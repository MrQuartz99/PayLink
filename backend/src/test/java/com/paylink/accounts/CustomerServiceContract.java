package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.BusinessRuleException;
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

    @Test
    void blockSetsIndefiniteManualBlockAndUnblockClearsIt() {
        CustomerProfile customer = givenCustomer("Block Contract", VerificationLevel.BASIC, null);

        CustomerProfile blocked =
                service().block(customer.id(), "Suspected fraud", "support", "SUPPORT");
        assertThat(blocked.blockedUntil()).isEqualTo(CustomerService.MANUAL_BLOCK_UNTIL);
        assertThat(service().profileOf(customer.id()).blockedUntil())
                .isEqualTo(CustomerService.MANUAL_BLOCK_UNTIL);

        CustomerProfile unblocked =
                service().unblock(customer.id(), "Cleared by KYC", "admin", "ADMIN");
        assertThat(unblocked.blockedUntil()).isNull();
        assertThat(service().profileOf(customer.id()).blockedUntil()).isNull();
    }

    @Test
    void blockAndUnblockRequireNonBlankReasonAndExistingCustomer() {
        CustomerProfile customer = givenCustomer("Reason Contract", VerificationLevel.BASIC, null);

        assertThatThrownBy(() -> service().block(customer.id(), "  ", "support", "SUPPORT"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("REASON_REQUIRED"));
        assertThatThrownBy(() -> service().unblock(customer.id(), null, "support", "SUPPORT"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("REASON_REQUIRED"));

        UUID missing = UUID.randomUUID();
        assertThatThrownBy(() -> service().block(missing, "Reason", "support", "SUPPORT"))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("CUSTOMER_NOT_FOUND"));
        assertThatThrownBy(() -> service().unblock(missing, "Reason", "support", "SUPPORT"))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("CUSTOMER_NOT_FOUND"));
    }
}
