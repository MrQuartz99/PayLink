package com.paylink.accounts.application;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service implementing the {@link CustomerService} public API (plan E15), replacing the
 * in-memory fake for real use. The wallet id comes from {@code wallet.owner_id} (plan D7 of #30): a
 * customer row without a wallet is treated as not found, which cannot happen for customers created
 * through registration or seeding.
 */
@Service
public class CustomerApplicationService implements CustomerService {

    private final CustomerJpaRepository customerRepository;
    private final WalletRepository walletRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public CustomerApplicationService(
            CustomerJpaRepository customerRepository,
            WalletRepository walletRepository,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.customerRepository = customerRepository;
        this.walletRepository = walletRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerProfile profileOf(UUID customerId) {
        CustomerEntity customer =
                customerRepository
                        .findById(customerId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "CUSTOMER_NOT_FOUND",
                                                "Customer not found: " + customerId));
        UUID walletId =
                walletRepository
                        .walletIdOfOwner(customerId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "WALLET_NOT_FOUND",
                                                "Wallet not found for customer " + customerId));
        return new CustomerProfile(
                customer.getId(),
                customer.getFullName(),
                customer.getPhone(),
                customer.getVerificationLevel(),
                customer.getBlockedUntil(),
                walletId);
    }

    @Override
    @Transactional
    public void blockUntil(UUID customerId, Instant blockedUntil, String reason) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(blockedUntil, "blockedUntil must not be null");
        Objects.requireNonNull(reason, "reason must not be null");

        int updated = customerRepository.updateBlockedUntil(customerId, blockedUntil);
        if (updated == 0) {
            throw new NotFoundException("CUSTOMER_NOT_FOUND", "Customer not found: " + customerId);
        }
        eventPublisher.publishEvent(
                new AdminActionPerformed(
                        "SYSTEM",
                        "SYSTEM",
                        "CUSTOMER_BLOCKED",
                        "CUSTOMER",
                        customerId.toString(),
                        reason,
                        Instant.now(clock)));
    }

    @Override
    @Transactional
    public CustomerProfile block(UUID customerId, String reason, String actor, String actorRole) {
        return setManualBlock(
                customerId, MANUAL_BLOCK_UNTIL, "CUSTOMER_BLOCKED", reason, actor, actorRole);
    }

    @Override
    @Transactional
    public CustomerProfile unblock(UUID customerId, String reason, String actor, String actorRole) {
        return setManualBlock(customerId, null, "CUSTOMER_UNBLOCKED", reason, actor, actorRole);
    }

    private CustomerProfile setManualBlock(
            UUID customerId,
            Instant blockedUntil,
            String action,
            String reason,
            String actor,
            String actorRole) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("REASON_REQUIRED", "A non-blank reason is required");
        }

        int updated = customerRepository.updateBlockedUntil(customerId, blockedUntil);
        if (updated == 0) {
            throw new NotFoundException("CUSTOMER_NOT_FOUND", "Customer not found: " + customerId);
        }
        eventPublisher.publishEvent(
                new AdminActionPerformed(
                        actor,
                        actorRole,
                        action,
                        "CUSTOMER",
                        customerId.toString(),
                        reason,
                        Instant.now(clock)));
        return profileOf(customerId);
    }
}
