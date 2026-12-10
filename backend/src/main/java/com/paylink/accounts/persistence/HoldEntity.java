package com.paylink.accounts.persistence;

import com.paylink.accounts.domain.HoldStatus;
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
 * Persistence entity for {@code accounts.hold}. Status moves ACTIVE -> CAPTURED or RELEASED only.
 */
@Entity
@Table(schema = "accounts", name = "hold")
public class HoldEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "reference", nullable = false, length = 60)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private HoldStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HoldEntity() {}

    public HoldEntity(UUID id, UUID walletId, BigDecimal amount, String reference) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.walletId = Objects.requireNonNull(walletId, "walletId must not be null");
        this.amount = Objects.requireNonNull(amount, "amount must not be null");
        this.reference = Objects.requireNonNull(reference, "reference must not be null");
        this.status = HoldStatus.ACTIVE;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /** ACTIVE -> CAPTURED: the held money is spent. */
    public void markCaptured() {
        this.status = HoldStatus.CAPTURED;
        this.updatedAt = Instant.now();
    }

    /** ACTIVE -> RELEASED: the held money goes back to available. */
    public void markReleased() {
        this.status = HoldStatus.RELEASED;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getWalletId() {
        return walletId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReference() {
        return reference;
    }

    public HoldStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
