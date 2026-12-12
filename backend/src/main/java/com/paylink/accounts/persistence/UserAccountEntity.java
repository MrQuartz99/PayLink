package com.paylink.accounts.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Persistence entity for {@code accounts.user_account} (V8): the single login table for every role.
 * {@code subjectId} is the customer, agent or staff id the login belongs to.
 */
@Entity
@Table(schema = "accounts", name = "user_account")
public class UserAccountEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "username", nullable = false, length = 60, unique = true)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "role", nullable = false, length = 10)
    private String role;

    @Column(name = "subject_id", nullable = false, unique = true)
    private UUID subjectId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected UserAccountEntity() {}

    public UserAccountEntity(
            UUID id,
            String username,
            String passwordHash,
            String role,
            UUID subjectId,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.username = Objects.requireNonNull(username, "username must not be null");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        this.role = Objects.requireNonNull(role, "role must not be null");
        this.subjectId = Objects.requireNonNull(subjectId, "subjectId must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getRole() {
        return role;
    }

    public UUID getSubjectId() {
        return subjectId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
