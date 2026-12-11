package com.paylink.fees.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Persistence layer JPA entity mapping {@code fees.promotion}. */
@Entity
@Table(schema = "fees", name = "promotion")
public class PromotionEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "biller_id", nullable = false)
    private UUID billerId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PromotionEntity() {}

    public UUID getId() {
        return id;
    }

    public UUID getBillerId() {
        return billerId;
    }

    public String getName() {
        return name;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
