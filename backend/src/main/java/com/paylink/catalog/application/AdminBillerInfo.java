package com.paylink.catalog.application;

import com.paylink.catalog.BillerCategory;
import java.util.UUID;

/** Admin biller list row (FR-6); {@code servicesCount} counts all services, active or not. */
public record AdminBillerInfo(
        UUID id,
        String code,
        String name,
        BillerCategory category,
        boolean active,
        long servicesCount) {}
