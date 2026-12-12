package com.paylink.accounts.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Persistence entity for {@code accounts.agent}. Credentials live in {@code user_account} (V8). */
@Entity
@Table(schema = "accounts", name = "agent")
public class AgentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "shop_name", nullable = false, length = 120)
    private String shopName;

    @Column(name = "terminal_code", nullable = false, length = 30, unique = true)
    private String terminalCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AgentEntity() {}

    public AgentEntity(UUID id, String shopName, String terminalCode, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.shopName = Objects.requireNonNull(shopName, "shopName must not be null");
        this.terminalCode = Objects.requireNonNull(terminalCode, "terminalCode must not be null");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() {
        return id;
    }

    public String getShopName() {
        return shopName;
    }

    public String getTerminalCode() {
        return terminalCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
