package com.paylink.fraud.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

/**
 * Persistence layer JPA entity mapping {@code fraud.fraud_setting}. Kept internal to {@code
 * fraud.persistence} so domain classes remain framework-free.
 */
@Entity
@Table(schema = "fraud", name = "fraud_setting")
public class FraudSettingEntity {

    @Id
    @Column(name = "key", nullable = false, length = 64)
    private String key;

    @Column(name = "value", nullable = false, length = 64)
    private String value;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FraudSettingEntity() {}

    public FraudSettingEntity(String key, String value, Instant updatedAt) {
        this.key = Objects.requireNonNull(key, "key must not be null");
        this.value = Objects.requireNonNull(value, "value must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public void updateValue(String value, Instant updatedAt) {
        this.value = Objects.requireNonNull(value, "value must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
