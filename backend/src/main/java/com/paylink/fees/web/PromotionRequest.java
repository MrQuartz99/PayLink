package com.paylink.fees.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Request body for creating or updating a biller zero-fee promotion window (FR-24). */
public record PromotionRequest(
        @Schema(
                        description = "Biller whose services get the zero-fee promotion",
                        example = "11111111-0000-4000-8000-000000000001")
                @NotNull
                UUID billerId,
        @Schema(description = "Promotion display name", example = "December Electricity Zero Fee")
                @NotBlank
                @Size(max = 120)
                String name,
        @Schema(
                        description = "Inclusive promotion start (ISO-8601 UTC)",
                        example = "2026-12-01T00:00:00Z")
                @NotNull
                Instant startsAt,
        @Schema(
                        description = "Inclusive promotion end (ISO-8601 UTC, after startsAt)",
                        example = "2026-12-31T23:59:59Z")
                @NotNull
                Instant endsAt,
        @Schema(
                        description = "Whether the promotion window is active (defaults to true)",
                        example = "true",
                        nullable = true)
                Boolean active,
        @Schema(
                        description = "Optional reason recorded in the audit log",
                        example = "Holiday promotion approved by management",
                        maxLength = 200,
                        nullable = true)
                @Size(max = 200)
                String reason) {}
