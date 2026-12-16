package com.paylink.fees.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Persistence layer JPA entity mapping {@code fees.fee_tier}. */
@Entity
@Table(schema = "fees", name = "fee_tier")
public class FeeTierEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fee_rule_id", nullable = false)
    private FeeRuleEntity feeRule;

    @Column(name = "up_to", precision = 19, scale = 2)
    private BigDecimal upTo;

    @Column(name = "fee", nullable = false, precision = 19, scale = 2)
    private BigDecimal fee;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected FeeTierEntity() {}

    public FeeTierEntity(UUID id, BigDecimal upTo, BigDecimal fee, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.upTo = upTo;
        this.fee = Objects.requireNonNull(fee, "fee must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    void assignRule(FeeRuleEntity feeRule) {
        this.feeRule = Objects.requireNonNull(feeRule, "feeRule must not be null");
    }

    public UUID getId() {
        return id;
    }

    public FeeRuleEntity getFeeRule() {
        return feeRule;
    }

    public BigDecimal getUpTo() {
        return upTo;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
