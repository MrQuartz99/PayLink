package com.paylink.accounts.application;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verification upgrade (FR-2, plan E12): one conditional UPDATE flips BASIC -> VERIFIED. Exactly
 * one {@link AdminActionPerformed} event is published, by the call that performed the flip;
 * verifying an already-VERIFIED customer is a no-op with no event, so concurrent approvals still
 * audit exactly once.
 */
@Service
public class CustomerVerification {

    private final CustomerJpaRepository customerRepository;
    private final ApplicationEventPublisher publisher;
    private final CurrentActor currentActor;
    private final Clock clock;

    public CustomerVerification(
            CustomerJpaRepository customerRepository,
            ApplicationEventPublisher publisher,
            CurrentActor currentActor,
            Clock clock) {
        this.customerRepository = customerRepository;
        this.publisher = publisher;
        this.currentActor = currentActor;
        this.clock = clock;
    }

    @Transactional
    public CustomerSummaryInfo verify(UUID customerId, String reason) {
        int updated =
                customerRepository.markVerifiedIfBasic(
                        customerId, VerificationLevel.VERIFIED, VerificationLevel.BASIC);
        CustomerEntity customer =
                customerRepository
                        .findById(customerId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "CUSTOMER_NOT_FOUND",
                                                "Customer not found: " + customerId));
        if (updated == 1) {
            publisher.publishEvent(
                    new AdminActionPerformed(
                            currentActor.current(),
                            currentActorRole(),
                            "CUSTOMER_VERIFIED",
                            "CUSTOMER",
                            customerId.toString(),
                            reason,
                            Instant.now(clock)));
        }
        return toInfo(customer);
    }

    static CustomerSummaryInfo toInfo(CustomerEntity customer) {
        return new CustomerSummaryInfo(
                customer.getId(),
                customer.getFullName(),
                customer.getPhone(),
                customer.getEmail(),
                customer.getVerificationLevel(),
                customer.getBlockedUntil(),
                customer.getCreatedAt());
    }

    private String currentActorRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return "SYSTEM";
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .findFirst()
                .orElse("SYSTEM");
    }
}
