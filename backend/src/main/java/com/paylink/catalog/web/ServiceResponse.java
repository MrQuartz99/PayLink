package com.paylink.catalog.web;

import com.paylink.catalog.ServiceInfo;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;

/** Web inbound DTO representing an active service with string-serialised {@link Money} bounds. */
public record ServiceResponse(
        UUID id,
        String code,
        String name,
        Money minAmount,
        Money maxAmount,
        List<InputFieldResponse> inputFields) {

    public static ServiceResponse from(ServiceInfo info) {
        return new ServiceResponse(
                info.id(),
                info.code(),
                info.name(),
                info.minAmount(),
                info.maxAmount(),
                info.inputFields().stream().map(InputFieldResponse::from).toList());
    }
}
