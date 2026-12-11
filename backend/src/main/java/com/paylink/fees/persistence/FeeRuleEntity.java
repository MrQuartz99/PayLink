package com.paylink.fees.persistence;

import com.paylink.fees.domain.FeeType;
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

    @OneToMany(mappedBy = "feeRule", fetch = FetchType.LAZY)
    @OrderBy("upTo ASC")
    private List<FeeTierEntity> tiers = new ArrayList<>();

    protected FeeRuleEntity() {}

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
