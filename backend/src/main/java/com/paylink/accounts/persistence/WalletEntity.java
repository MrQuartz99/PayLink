package com.paylink.accounts.persistence;

import com.paylink.accounts.domain.WalletOwnerType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Persistence entity for {@code accounts.wallet}. Deliberately has no balance column: balances are
 * SUM()s over the ledger (plan D1).
 */
@Entity
@Table(schema = "accounts", name = "wallet")
public class WalletEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false, unique = true)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 15)
    private WalletOwnerType ownerType;

    // CHAR(3) to match the column type in V2; SqlTypes.CHAR because Hibernate validates the
    // JDBC type strictly and a plain String would expect VARCHAR.
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency", nullable = false, length = 3, columnDefinition = "CHAR(3)")
    private String currency;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected WalletEntity() {}

    public WalletEntity(UUID id, UUID ownerId, WalletOwnerType ownerType) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId must not be null");
        this.ownerType = Objects.requireNonNull(ownerType, "ownerType must not be null");
        this.currency = "EGP";
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public WalletOwnerType getOwnerType() {
        return ownerType;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
