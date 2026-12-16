package com.paylink.accounts.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for {@code POST /api/v1/support/customers/{id}/block} and {@code /unblock} (FR-21).
 */
public record CustomerBlockRequest(
        @Schema(
                        description =
                                "Documented reason for the block or unblock (written to the audit log)",
                        example = "Suspected fraud reported by customer")
                @NotBlank
                @Size(min = 3, max = 200)
                String reason) {}
