package com.paylink.accounts.application;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.accounts.persistence.UserAccountEntity;
import com.paylink.accounts.persistence.UserAccountJpaRepository;
import com.paylink.shared.ConflictException;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration use case (FR-1, plan E7): normalise the input, reject duplicate phone/email, insert
 * the BASIC customer plus its login (username = phone, BCrypt password), and open the wallet. The
 * wallet starts at 0.00 because it has no ledger rows yet.
 */
@Service
public class CustomerRegistration {

    /** What registration created; the web layer maps this to its response DTO. */
    public record Registered(UUID customerId, UUID walletId) {}

    private static final Pattern CONSTRAINT_NAME =
            Pattern.compile("violates unique constraint\\s+\"([^\"]+)\"");

    private final CustomerJpaRepository customerRepository;
    private final UserAccountJpaRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final WalletOpening walletOpening;

    public CustomerRegistration(
            CustomerJpaRepository customerRepository,
            UserAccountJpaRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            WalletOpening walletOpening) {
        this.customerRepository = customerRepository;
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.walletOpening = walletOpening;
    }

    @Transactional
    public Registered register(String fullName, String phone, String email, String rawPassword) {
        String name = fullName.trim();
        String normalizedEmail = email.trim().toLowerCase();
        // Friendly pre-checks in a fixed order (phone before email); the unique constraints
        // below are the real guard against two registrations racing.
        if (customerRepository.findByPhone(phone).isPresent()) {
            throw duplicatePhone(phone);
        }
        if (customerRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new ConflictException(
                    "DUPLICATE_EMAIL", "Email already registered: " + normalizedEmail);
        }
        UUID customerId = UUID.randomUUID();
        try {
            customerRepository.saveAndFlush(
                    new CustomerEntity(
                            customerId,
                            name,
                            phone,
                            normalizedEmail,
                            VerificationLevel.BASIC,
                            null,
                            Instant.now()));
            userAccountRepository.saveAndFlush(
                    new UserAccountEntity(
                            UUID.randomUUID(),
                            phone, // username is the phone number (plan E2)
                            passwordEncoder.encode(rawPassword),
                            "CUSTOMER",
                            customerId,
                            Instant.now()));
        } catch (DataIntegrityViolationException e) {
            // A concurrent registration won the race. Do not query the (aborted) transaction
            // again; map the constraint Postgres reported to the public error code.
            throw duplicateFor(e, phone, normalizedEmail);
        }
        UUID walletId = walletOpening.open(customerId, WalletOwnerType.CUSTOMER);
        return new Registered(customerId, walletId);
    }

    private RuntimeException duplicateFor(
            DataIntegrityViolationException e, String phone, String email) {
        String constraint = constraintNameOf(e);
        if (RegistrationConstraintNames.CUSTOMER_PHONE_KEY.equals(constraint)
                || RegistrationConstraintNames.USER_ACCOUNT_USERNAME_KEY.equals(constraint)) {
            return duplicatePhone(phone);
        }
        if (RegistrationConstraintNames.CUSTOMER_EMAIL_KEY.equals(constraint)) {
            return new ConflictException("DUPLICATE_EMAIL", "Email already registered: " + email);
        }
        return e; // some other integrity problem: surface it as-is instead of guessing
    }

    private ConflictException duplicatePhone(String phone) {
        return new ConflictException("DUPLICATE_PHONE", "Phone already registered: " + phone);
    }

    private String constraintNameOf(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message != null) {
                Matcher matcher = CONSTRAINT_NAME.matcher(message);
                if (matcher.find()) {
                    return matcher.group(1);
                }
            }
        }
        return null;
    }
}
