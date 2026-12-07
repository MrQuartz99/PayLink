package com.paylink.catalog.web;

import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.BillerInfo;
import java.util.List;
import java.util.UUID;

/** Web inbound DTO representing an active biller and its active services. */
public record BillerResponse(
        UUID id,
        String code,
        String name,
        BillerCategory category,
        List<ServiceResponse> services) {

    public static BillerResponse from(BillerInfo info) {
        return new BillerResponse(
                info.id(),
                info.code(),
                info.name(),
                info.category(),
                info.services().stream().map(ServiceResponse::from).toList());
    }
}
