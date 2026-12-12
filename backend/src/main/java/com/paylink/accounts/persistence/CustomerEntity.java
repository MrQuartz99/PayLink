package com.paylink.accounts.persistence;

import com.paylink.accounts.VerificationLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Persistence entity for {@code accounts.customer}. Credentials live in {@code user_account} (V8).
 */
@Entity
@Table(schema = "accounts", name = "customer")
public class CustomerEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "phone", nullable = false, length = 20, unique = true)
    private String phone;

    @Column(name = "email", nullable = false, length = 120, unique = true)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_level", nullable = false, length = 10)
    private VerificationLevel verificationLevel;

    @Column(name = "blocked_until")
    private Instant blockedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CustomerEntity() {}

    public CustomerEntity(
            UUID id,
            String fullName,
            String phone,
            String email,
            VerificationLevel verificationLevel,
            Instant blockedUntil,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.fullName = Objects.requireNonNull(fullName, "fullName must not be null");
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.verificationLevel =
                Objects.requireNonNull(verificationLevel, "verificationLevel must not be null");
        this.blockedUntil = blockedUntil;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public VerificationLevel getVerificationLevel() {
        return verificationLevel;
    }

    public Instant getBlockedUntil() {
        return blockedUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
