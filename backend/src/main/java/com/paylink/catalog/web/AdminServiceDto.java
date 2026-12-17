package com.paylink.catalog.web;

import com.paylink.catalog.application.AdminServiceInfo;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;

/** One service in the admin biller detail (FR-6); money bounds serialise as decimal strings. */
public record AdminServiceDto(
        UUID id,
        String code,
        String name,
        Money minAmount,
        Money maxAmount,
        boolean active,
        List<InputFieldResponse> inputFields) {

    public static AdminServiceDto from(AdminServiceInfo info) {
        return new AdminServiceDto(
                info.id(),
                info.code(),
                info.name(),
                info.minAmount(),
                info.maxAmount(),
                info.active(),
                info.inputFields().stream().map(InputFieldResponse::from).toList());
    }
}
