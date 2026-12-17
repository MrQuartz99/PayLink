package com.paylink.catalog.application;

import com.paylink.catalog.BillerCategory;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Admin biller detail (FR-6): the biller plus every service, active or not. */
public record AdminBillerDetailInfo(
        UUID id,
        String code,
        String name,
        BillerCategory category,
        boolean active,
        Instant updatedAt,
        List<AdminServiceInfo> services) {}
