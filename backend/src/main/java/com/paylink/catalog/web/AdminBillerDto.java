package com.paylink.catalog.web;

import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.application.AdminBillerInfo;
import java.util.UUID;

/** Admin biller list row (FR-6). */
public record AdminBillerDto(
        UUID id,
        String code,
        String name,
        BillerCategory category,
        boolean active,
        long servicesCount) {

    public static AdminBillerDto from(AdminBillerInfo info) {
        return new AdminBillerDto(
                info.id(),
                info.code(),
                info.name(),
                info.category(),
                info.active(),
                info.servicesCount());
    }
}
