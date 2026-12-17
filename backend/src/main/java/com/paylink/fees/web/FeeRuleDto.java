package com.paylink.fees.web;

import com.paylink.fees.application.FeeAdminService.FeeRuleView;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeType;
import com.paylink.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Fee rule representation returned to admins (FR-24). */
public record FeeRuleDto(
        @Schema(example = "77777777-0000-4000-8000-000000000001") UUID id,
        @Schema(example = "22222222-0000-4000-8000-000000000001") UUID serviceId,
        @Schema(example = "ELECTRICITY_BILL") String serviceCode,
        @Schema(example = "FIXED") FeeType type,
        @Schema(example = "2.50", nullable = true) Money fixedAmount,
        @Schema(example = "0.015", nullable = true) String percentageRate,
        @Schema(example = "1.00", nullable = true) Money minFee,
        @Schema(nullable = true) List<FeeTierDto> tiers,
        @Schema(example = "true") boolean active) {

    public static FeeRuleDto from(FeeRuleView view) {
        FeeRule rule = view.rule();
        return new FeeRuleDto(
                rule.id(),
                rule.serviceId(),
                view.serviceCode(),
                rule.type(),
                rule.fixedAmount(),
                formatPercentage(rule.percentage()),
                rule.minimumFee(),
                rule.tiers().stream().map(FeeTierDto::from).toList(),
                rule.active());
    }

    private static String formatPercentage(BigDecimal percentage) {
        return percentage == null ? null : percentage.stripTrailingZeros().toPlainString();
    }
}
