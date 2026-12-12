package com.paylink.accounts;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.WalletOpening;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Runs the {@link CustomerService} contract against the real JPA service. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CustomerApplicationServiceContractTest extends CustomerServiceContract {

    @Autowired private CustomerService customerService;
    @Autowired private CustomerJpaRepository customerRepository;
    @Autowired private WalletOpening walletOpening;

    @Override
    protected CustomerService service() {
        return customerService;
    }

    @Override
    protected CustomerProfile givenCustomer(
            String fullName, VerificationLevel level, Instant blockedUntil) {
        UUID customerId = UUID.randomUUID();
        String suffix = customerId.toString().replace("-", "").substring(0, 8);
        customerRepository.save(
                new CustomerEntity(
                        customerId,
                        fullName,
                        "01" + suffix,
                        "user-" + suffix + "@example.com",
                        level,
                        blockedUntil,
                        Instant.now()));
        UUID walletId = walletOpening.open(customerId, WalletOwnerType.CUSTOMER);
        CustomerEntity saved = customerRepository.findById(customerId).orElseThrow();
        return new CustomerProfile(
                customerId, fullName, saved.getPhone(), level, blockedUntil, walletId);
    }
}
