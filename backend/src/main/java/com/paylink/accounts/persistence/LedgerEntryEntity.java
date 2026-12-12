package com.paylink.accounts.persistence;

import com.paylink.accounts.LedgerEntryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Persistence entity for {@code accounts.ledger_entry}. Append-only: this class has no setters, and
 * the database rejects UPDATE/DELETE with a trigger (V4).
 */
@Entity
@Table(schema = "accounts", name = "ledger_entry")
public class LedgerEntryEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 15)
    private LedgerEntryType type;

    @Column(name = "available_delta", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableDelta;

    @Column(name = "held_delta", nullable = false, precision = 19, scale = 2)
    private BigDecimal heldDelta;

    @Column(name = "reference", nullable = false, length = 60)
    private String reference;

    @Column(name = "hold_id")
    private UUID holdId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected LedgerEntryEntity() {}

    public LedgerEntryEntity(
            UUID id,
            UUID walletId,
            LedgerEntryType type,
            BigDecimal availableDelta,
            BigDecimal heldDelta,
            String reference,
            UUID holdId,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.walletId = Objects.requireNonNull(walletId, "walletId must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.availableDelta =
                Objects.requireNonNull(availableDelta, "availableDelta must not be null");
        this.heldDelta = Objects.requireNonNull(heldDelta, "heldDelta must not be null");
        this.reference = Objects.requireNonNull(reference, "reference must not be null");
        this.holdId = holdId;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public UUID getWalletId() {
        return walletId;
    }

    public LedgerEntryType getType() {
        return type;
    }

    public BigDecimal getAvailableDelta() {
        return availableDelta;
    }

    public BigDecimal getHeldDelta() {
        return heldDelta;
    }

    public String getReference() {
        return reference;
    }

    public UUID getHoldId() {
        return holdId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
