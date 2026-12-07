package com.paylink.catalog.domain;

import com.paylink.catalog.BillerCategory;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Domain layer aggregate root (plain Java, no framework annotations): represents a biller and
 * filters its services down to active ones.
 */
public class Biller {

    private final UUID id;
    private final String code;
    private final String name;
    private final BillerCategory category;
    private final boolean active;
    private final List<BillerService> services;

    public Biller(
            UUID id,
            String code,
            String name,
            BillerCategory category,
            boolean active,
            List<BillerService> services) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.code = Objects.requireNonNull(code, "code must not be null");
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.category = Objects.requireNonNull(category, "category must not be null");
        this.active = active;
        this.services = List.copyOf(services);
    }

    public UUID id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public BillerCategory category() {
        return category;
    }

    public boolean active() {
        return active;
    }

    public List<BillerService> services() {
        return services;
    }

    /** Returns only services that are currently enabled. */
    public List<BillerService> activeServices() {
        return services.stream().filter(BillerService::active).toList();
    }
}
