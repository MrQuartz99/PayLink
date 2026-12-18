package com.paylink.accounts.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.WalletService;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.accounts.persistence.UserAccountEntity;
import com.paylink.accounts.persistence.UserAccountJpaRepository;
import com.paylink.shared.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Plan E5: demo logins are seeded into the database with BCrypt hashes, idempotently. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DemoDataSeederTest {

    @Autowired private DemoDataSeeder seeder;
    @Autowired private AccountsProperties accountsProperties;
    @Autowired private UserAccountJpaRepository userAccountRepository;
    @Autowired private CustomerJpaRepository customerRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private WalletService walletService;

    @Test
    void demoCustomerWalletHasTheConfiguredOpeningBalance() {
        AccountsProperties.DemoUser demoCustomer =
                accountsProperties.demo().users().stream()
                        .filter(user -> user.username().equals("customer"))
                        .findFirst()
                        .orElseThrow();

        var walletId = walletService.walletIdOf(demoCustomer.subjectId());
        var balance = walletService.balanceOf(walletId);

        assertThat(balance.available())
                .isEqualTo(Money.of(accountsProperties.demo().openingBalance()));
        assertThat(balance.held()).isEqualTo(Money.zero());
    }

    @Test
    void storedDemoPasswordIsABcryptHashNotPlainText() {
        UserAccountEntity demoLogin =
                userAccountRepository.findByUsername("customer").orElseThrow();

        assertThat(demoLogin.getPasswordHash()).startsWith("{bcrypt}$2");
        assertThat(demoLogin.getPasswordHash()).isNotEqualTo(accountsProperties.demo().password());
        assertThat(
                        passwordEncoder.matches(
                                accountsProperties.demo().password(), demoLogin.getPasswordHash()))
                .isTrue();
    }

    @Test
    void seederIsIdempotentWhenRunAgain() {
        long usersBefore = userAccountRepository.count();
        long customersBefore = customerRepository.count();
        UUID demoCustomerId =
                accountsProperties.demo().users().stream()
                        .filter(user -> user.username().equals("customer"))
                        .findFirst()
                        .orElseThrow()
                        .subjectId();

        seeder.run(Mockito.mock(ApplicationArguments.class));
        seeder.run(Mockito.mock(ApplicationArguments.class));

        assertThat(userAccountRepository.count()).isEqualTo(usersBefore);
        assertThat(customerRepository.count()).isEqualTo(customersBefore);
        // Opening balance credited exactly once, not once per seeder run.
        var balance = walletService.balanceOf(walletService.walletIdOf(demoCustomerId));
        assertThat(balance.available())
                .isEqualTo(Money.of(accountsProperties.demo().openingBalance()));
    }

    @Test
    void demoAgentWalletGetsItsOpeningFloatOnlyOnce() {
        UUID demoAgentId =
                accountsProperties.demo().users().stream()
                        .filter(user -> user.username().equals("agent"))
                        .findFirst()
                        .orElseThrow()
                        .subjectId();
        var walletId = walletService.walletIdOf(demoAgentId);
        var before = walletService.balanceOf(walletId);

        seeder.run(Mockito.mock(ApplicationArguments.class));

        // Agent payments are funded from the agent wallet (FR-17), so the demo agent needs a
        // float; other tests may already have spent some, so check it was credited and not twice.
        assertThat(before.available().amount())
                .isPositive()
                .isLessThanOrEqualTo(accountsProperties.demo().agentOpeningBalance());
        assertThat(walletService.balanceOf(walletId)).isEqualTo(before);
    }
}
