package com.paylink.accounts.application;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.WalletService;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.AgentEntity;
import com.paylink.accounts.persistence.AgentJpaRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.accounts.persistence.StaffUserEntity;
import com.paylink.accounts.persistence.StaffUserJpaRepository;
import com.paylink.accounts.persistence.UserAccountEntity;
import com.paylink.accounts.persistence.UserAccountJpaRepository;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the configured demo logins into the database at startup (plan E5/E6), instead of the old
 * in-memory demo users. Idempotent: a demo user whose username already exists is skipped, so
 * restarts never duplicate rows or credit the opening balance twice. A newly created demo customer
 * wallet receives one {@code TOP_UP} credit of the configured opening balance.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private final AccountsProperties accountsProperties;
    private final CustomerJpaRepository customerRepository;
    private final AgentJpaRepository agentRepository;
    private final StaffUserJpaRepository staffUserRepository;
    private final UserAccountJpaRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final WalletOpening walletOpening;
    private final WalletService walletService;
    private final WalletRepository walletRepository;

    private static final String AGENT_OPENING_REFERENCE = "DEMO-AGENT-OPENING";

    public DemoDataSeeder(
            AccountsProperties accountsProperties,
            CustomerJpaRepository customerRepository,
            AgentJpaRepository agentRepository,
            StaffUserJpaRepository staffUserRepository,
            UserAccountJpaRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            WalletOpening walletOpening,
            WalletService walletService,
            WalletRepository walletRepository) {
        this.accountsProperties = accountsProperties;
        this.customerRepository = customerRepository;
        this.agentRepository = agentRepository;
        this.staffUserRepository = staffUserRepository;
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.walletOpening = walletOpening;
        this.walletService = walletService;
        this.walletRepository = walletRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AccountsProperties.Demo demo = accountsProperties.demo();
        if (!demo.enabled()) {
            return;
        }
        for (AccountsProperties.DemoUser user : demo.users()) {
            if (userAccountRepository.existsByUsername(user.username())) {
                continue; // already seeded (or registered): never overwrite, never re-credit
            }
            seedSubjectRow(user);
            userAccountRepository.save(
                    new UserAccountEntity(
                            UUID.randomUUID(),
                            user.username(),
                            passwordEncoder.encode(demo.password()),
                            user.role(),
                            user.subjectId(),
                            Instant.now()));
            seedWallet(user, demo);
        }
        creditAgentFloats(demo);
    }

    /**
     * Agent payments are funded from the agent's wallet (FR-17), so each demo agent gets the
     * configured float once. Checked by ledger reference rather than at creation, so a database
     * seeded before this setting existed is topped up on the next start, and never twice.
     */
    private void creditAgentFloats(AccountsProperties.Demo demo) {
        if (demo.agentOpeningBalance().signum() == 0) {
            return;
        }
        for (AccountsProperties.DemoUser user : demo.users()) {
            if (!"AGENT".equals(user.role())) {
                continue;
            }
            UUID walletId = walletOpening.open(user.subjectId(), WalletOwnerType.AGENT);
            if (!walletRepository.hasEntry(walletId, AGENT_OPENING_REFERENCE)) {
                walletService.credit(
                        walletId,
                        Money.of(demo.agentOpeningBalance()),
                        LedgerEntryType.TOP_UP,
                        AGENT_OPENING_REFERENCE);
            }
        }
    }

    private void seedSubjectRow(AccountsProperties.DemoUser user) {
        switch (user.role()) {
            case "CUSTOMER" ->
                    customerRepository.save(
                            new CustomerEntity(
                                    user.subjectId(),
                                    user.displayName(),
                                    required(user.phone(), "phone", user.username()),
                                    required(user.email(), "email", user.username()).toLowerCase(),
                                    VerificationLevel.BASIC,
                                    null,
                                    Instant.now()));
            case "AGENT" ->
                    agentRepository.save(
                            new AgentEntity(
                                    user.subjectId(),
                                    user.displayName(), // shop name = display name (plan E6)
                                    required(user.terminalCode(), "terminal-code", user.username()),
                                    Instant.now()));
            case "ADMIN", "SUPPORT" ->
                    staffUserRepository.save(
                            new StaffUserEntity(
                                    user.subjectId(),
                                    user.displayName(),
                                    required(user.email(), "email", user.username()).toLowerCase(),
                                    user.role()));
            default ->
                    throw new IllegalStateException(
                            "Unknown demo role '" + user.role() + "' for user " + user.username());
        }
    }

    private void seedWallet(AccountsProperties.DemoUser user, AccountsProperties.Demo demo) {
        switch (user.role()) {
            case "CUSTOMER" -> {
                UUID walletId = walletOpening.open(user.subjectId(), WalletOwnerType.CUSTOMER);
                if (demo.openingBalance().signum() != 0) {
                    walletService.credit(
                            walletId,
                            Money.of(demo.openingBalance()),
                            LedgerEntryType.TOP_UP,
                            "DEMO-OPENING");
                }
            }
            case "AGENT" -> walletOpening.open(user.subjectId(), WalletOwnerType.AGENT);
            default -> {
                // Staff users have no wallet.
            }
        }
    }

    private String required(String value, String field, String username) {
        return Objects.requireNonNull(value, "demo user " + username + " needs a " + field);
    }
}
