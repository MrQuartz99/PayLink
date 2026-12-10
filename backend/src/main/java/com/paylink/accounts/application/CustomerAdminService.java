package com.paylink.accounts.application;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin customer search (FR-2, plan E16): newest first, size clamped to the configured cap. */
@Service
public class CustomerAdminService {

    private final CustomerJpaRepository customerRepository;
    private final AccountsProperties accountsProperties;

    public CustomerAdminService(
            CustomerJpaRepository customerRepository, AccountsProperties accountsProperties) {
        this.customerRepository = customerRepository;
        this.accountsProperties = accountsProperties;
    }

    @Transactional(readOnly = true)
    public Page<CustomerSummaryInfo> list(
            String query, VerificationLevel level, int page, int size) {
        String normalizedQuery = query == null ? "" : query.trim();
        int clampedSize = Math.min(size, accountsProperties.maxPageSize());
        return customerRepository
                .search(normalizedQuery, level, PageRequest.of(page, clampedSize))
                .map(
                        customer ->
                                new CustomerSummaryInfo(
                                        customer.getId(),
                                        customer.getFullName(),
                                        customer.getPhone(),
                                        customer.getEmail(),
                                        customer.getVerificationLevel(),
                                        customer.getBlockedUntil(),
                                        customer.getCreatedAt()));
    }
}
