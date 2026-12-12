package com.paylink.accounts.application;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.shared.NotFoundException;
import java.util.UUID;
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

    public CustomerApplicationService(
            CustomerJpaRepository customerRepository, WalletRepository walletRepository) {
        this.customerRepository = customerRepository;
        this.walletRepository = walletRepository;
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
}
