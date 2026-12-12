package com.paylink.payments.web;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Request payload for {@code POST /api/v1/payments} (FR-9). */
public record PayRequestDto(@NotNull(message = "inquiryId is required") UUID inquiryId) {}
