package com.paylink.fees.persistence;

import com.paylink.fees.domain.FeeType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Persistence layer JPA entity mapping {@code fees.fee_rule}. Kept internal to {@code
 * fees.persistence} so domain classes remain framework-free.
 */
@Entity
@Table(schema = "fees", name = "fee_rule")
public class FeeRuleEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "service_id", nullable = false, unique = true)
    private UUID serviceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private FeeType type;

    @Column(name = "fixed_amount", precision = 19, scale = 2)
    private BigDecimal fixedAmount;

    @Column(name = "percentage", precision = 5, scale = 4)
    private BigDecimal percentage;

    @Column(name = "minimum_fee", precision = 19, scale = 2)
    private BigDecimal minimumFee;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(
            mappedBy = "feeRule",
            fetch = FetchType.LAZY,
            cascade = CascadeType.ALL,
            orphanRemoval = true)
    @OrderBy("upTo ASC")
    private List<FeeTierEntity> tiers = new ArrayList<>();

    protected FeeRuleEntity() {}

    public FeeRuleEntity(
            UUID id,
            UUID serviceId,
            FeeType type,
            BigDecimal fixedAmount,
            BigDecimal percentage,
            BigDecimal minimumFee,
            boolean active,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.serviceId = Objects.requireNonNull(serviceId, "serviceId must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.fixedAmount = fixedAmount;
        this.percentage = percentage;
        this.minimumFee = minimumFee;
        this.active = active;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void update(
            UUID serviceId,
            FeeType type,
            BigDecimal fixedAmount,
            BigDecimal percentage,
            BigDecimal minimumFee,
            boolean active,
            Instant updatedAt) {
        this.serviceId = Objects.requireNonNull(serviceId, "serviceId must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.fixedAmount = fixedAmount;
        this.percentage = percentage;
        this.minimumFee = minimumFee;
        this.active = active;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void clearTiers() {
        tiers.clear();
    }

    public void addTier(FeeTierEntity tier) {
        Objects.requireNonNull(tier, "tier must not be null");
        tier.assignRule(this);
        tiers.add(tier);
    }

    public UUID getId() {
        return id;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public FeeType getType() {
        return type;
    }

    public BigDecimal getFixedAmount() {
        return fixedAmount;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public BigDecimal getMinimumFee() {
        return minimumFee;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<FeeTierEntity> getTiers() {
        return tiers;
    }
}
