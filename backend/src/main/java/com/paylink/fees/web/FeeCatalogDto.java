package com.paylink.fees.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Current fee rules and promotion windows (FR-24). */
public record FeeCatalogDto(
        @Schema(description = "All configured fee rules") List<FeeRuleDto> rules,
        @Schema(description = "All configured promotion windows") List<PromotionDto> promotions) {}
