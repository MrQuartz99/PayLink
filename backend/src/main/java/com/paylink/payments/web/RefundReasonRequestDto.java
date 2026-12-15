package com.paylink.payments.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request payload carrying a required reason for refund requests and support decisions (FR-27). */
public record RefundReasonRequestDto(
        @NotBlank(message = "reason is required")
                @Size(max = 200, message = "reason must be at most 200 characters")
                String reason) {}
