package com.paylink.payments.web;

import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;

/** Request payload for {@code POST /api/v1/payments/inquiries} (FR-8). */
public record InquiryRequestDto(
        @NotNull(message = "serviceId is required") UUID serviceId,
        @NotNull(message = "inputs is required") Map<String, String> inputs) {}
