package com.paylink.fees.web;

import com.paylink.fees.domain.Promotion;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Promotion window representation returned to admins (FR-24). */
public record PromotionDto(
        @Schema(example = "88888888-0000-4000-8000-000000000001") UUID id,
        @Schema(example = "11111111-0000-4000-8000-000000000001") UUID billerId,
        @Schema(example = "New Year Electricity Zero Fee Promo") String name,
        @Schema(example = "2026-01-01T00:00:00Z") Instant startsAt,
        @Schema(example = "2026-01-31T23:59:59Z") Instant endsAt,
        @Schema(example = "true") boolean active) {

    public static PromotionDto from(Promotion promotion) {
        return new PromotionDto(
                promotion.id(),
                promotion.billerId(),
                promotion.name(),
                promotion.startsAt(),
                promotion.endsAt(),
                promotion.active());
    }
}
