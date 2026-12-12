package com.paylink.accounts.application;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletBalance;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.accounts.persistence.LedgerEntryEntity;
import com.paylink.accounts.persistence.LedgerEntryJpaRepository;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read side for FR-3: wallet summary and ledger history for the signed-in customer. Balances still
 * come only from ledger SUM()s via {@link WalletRepository} (FR-5).
 */
@Service
public class WalletReadService {

    private final CustomerJpaRepository customerRepository;
    private final WalletRepository walletRepository;
    private final LedgerEntryJpaRepository ledgerEntryRepository;
    private final AccountsProperties accountsProperties;

    public WalletReadService(
            CustomerJpaRepository customerRepository,
            WalletRepository walletRepository,
            LedgerEntryJpaRepository ledgerEntryRepository,
            AccountsProperties accountsProperties) {
        this.customerRepository = customerRepository;
        this.walletRepository = walletRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.accountsProperties = accountsProperties;
    }

    @Transactional(readOnly = true)
    public WalletSummaryInfo summary(UUID customerId) {
        CustomerEntity customer = requireCustomer(customerId);
        UUID walletId = requireWalletId(customerId);
        var wallet = walletRepository.balances(walletId);
        return new WalletSummaryInfo(
                new WalletBalance(wallet.walletId(), wallet.available(), wallet.held()),
                customer.getVerificationLevel());
    }

    /**
     * Newest-first ledger page (plan E16): {@code created_at DESC, id} order, {@code size} clamped
     * to the configured maximum. {@code type} may be null for "all types".
     */
    @Transactional(readOnly = true)
    public Page<LedgerEntryInfo> ledger(
            UUID customerId, LedgerEntryType type, int page, int requestedSize) {
        requireCustomer(customerId);
        UUID walletId = requireWalletId(customerId);
        int size = Math.min(requestedSize, accountsProperties.maxPageSize());
        var pageable = PageRequest.of(page, size);
        Page<LedgerEntryEntity> entries =
                type == null
                        ? ledgerEntryRepository.findByWalletIdOrderByCreatedAtDescIdAsc(
                                walletId, pageable)
                        : ledgerEntryRepository.findByWalletIdAndTypeOrderByCreatedAtDescIdAsc(
                                walletId, type, pageable);
        return new PageImpl<>(
                entries.getContent().stream().map(this::toInfo).toList(),
                pageable,
                entries.getTotalElements());
    }

    private CustomerEntity requireCustomer(UUID customerId) {
        return customerRepository
                .findById(customerId)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "CUSTOMER_NOT_FOUND", "Customer not found: " + customerId));
    }

    private UUID requireWalletId(UUID customerId) {
        return walletRepository
                .walletIdOfOwner(customerId)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "WALLET_NOT_FOUND",
                                        "Wallet not found for customer " + customerId));
    }

    private LedgerEntryInfo toInfo(LedgerEntryEntity entry) {
        return new LedgerEntryInfo(
                entry.getId(),
                entry.getType(),
                Money.of(entry.getAvailableDelta()),
                Money.of(entry.getHeldDelta()),
                entry.getReference(),
                entry.getCreatedAt());
    }
}
