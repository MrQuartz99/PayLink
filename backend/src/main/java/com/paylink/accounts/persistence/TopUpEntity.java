package com.paylink.accounts.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Persistence entity for {@code accounts.top_up} (V9): one row per successful top-up. */
@Entity
@Table(schema = "accounts", name = "top_up")
public class TopUpEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "reference", nullable = false, length = 60, unique = true)
    private String reference;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TopUpEntity() {}

    public TopUpEntity(
            UUID id,
            UUID walletId,
            String idempotencyKey,
            BigDecimal amount,
            String reference,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.walletId = Objects.requireNonNull(walletId, "walletId must not be null");
        this.idempotencyKey =
                Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
        this.amount = Objects.requireNonNull(amount, "amount must not be null");
        this.reference = Objects.requireNonNull(reference, "reference must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getWalletId() {
        return walletId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReference() {
        return reference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
