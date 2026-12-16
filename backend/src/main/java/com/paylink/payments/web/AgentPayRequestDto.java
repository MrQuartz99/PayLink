package com.paylink.payments.web;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Request payload for {@code POST /api/v1/agent/payments} (FR-17). */
public record AgentPayRequestDto(
        @NotNull(message = "inquiryId is required") UUID inquiryId,
        @NotNull(message = "customerId is required") UUID customerId) {}
