package com.paylink.catalog.web;

import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.application.AdminBillerDetailInfo;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Admin biller detail (FR-6): every service, active or not, plus the last-change timestamp. */
public record AdminBillerDetailDto(
        UUID id,
        String code,
        String name,
        BillerCategory category,
        boolean active,
        Instant updatedAt,
        List<AdminServiceDto> services) {

    public static AdminBillerDetailDto from(AdminBillerDetailInfo info) {
        return new AdminBillerDetailDto(
                info.id(),
                info.code(),
                info.name(),
                info.category(),
                info.active(),
                info.updatedAt(),
                info.services().stream().map(AdminServiceDto::from).toList());
    }
}
