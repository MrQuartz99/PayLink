package com.paylink.fees.web;

import com.paylink.fees.application.FeeAdminService;
import com.paylink.fees.application.FeeAdminService.FeeRuleCommand;
import com.paylink.fees.application.FeeAdminService.FeeRuleView;
import com.paylink.fees.application.FeeAdminService.FeeTierCommand;
import com.paylink.fees.application.FeeAdminService.PromotionCommand;
import com.paylink.fees.domain.Promotion;
import com.paylink.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin endpoints for runtime fee-rule and promotion configuration (FR-24). Changes are validated
 * and persisted immediately so subsequent bill inquiries and payments use the new values.
 */
@RestController
@RequestMapping("/api/v1/admin/fees")
@Tag(
        name = "Admin fees",
        description = "Runtime configuration of fee rules and promotion windows (FR-24)")
public class AdminFeesController {

    private final FeeAdminService feeAdminService;

    public AdminFeesController(FeeAdminService feeAdminService) {
        this.feeAdminService = feeAdminService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "List fee rules and promotions",
            description =
                    "Returns every configured fee rule (with its catalog service code) and every"
                            + " biller promotion window so admins can edit them without a"
                            + " redeploy.")
    @ApiResponse(responseCode = "200", description = "Fee rules and promotions")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    public FeeCatalogDto list() {
        List<FeeRuleDto> rules =
                feeAdminService.listFeeRules().stream().map(FeeRuleDto::from).toList();
        List<PromotionDto> promotions =
                feeAdminService.listPromotions().stream().map(PromotionDto::from).toList();
        return new FeeCatalogDto(rules, promotions);
    }

    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Create a fee rule",
            description =
                    "Creates a FIXED, PERCENTAGE or TIERED fee rule for a catalog service. The rule"
                            + " takes effect immediately for subsequent quotes and payments and an"
                            + " audit entry is written.")
    @ApiResponse(responseCode = "201", description = "Fee rule created")
    @ApiResponse(
            responseCode = "400",
            description = "Request body invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(
            responseCode = "409",
            description =
                    "A fee rule already exists for the service (code FEE_RULE_ALREADY_EXISTS)")
    @ApiResponse(
            responseCode = "422",
            description = "Invalid fee values or unknown service (code INVALID_FEE_RULE)")
    public ResponseEntity<FeeRuleDto> createFeeRule(
            Authentication authentication, @Valid @RequestBody FeeRuleRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        FeeRuleView created =
                feeAdminService.createFeeRule(toCommand(request), actor.username(), actor.role());
        return ResponseEntity.status(HttpStatus.CREATED).body(FeeRuleDto.from(created));
    }

    @PutMapping(
            path = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Update a fee rule",
            description =
                    "Replaces a fee rule's strategy, amounts, tiers, active flag and service. The"
                            + " new values apply immediately to subsequent quotes while existing"
                            + " payments keep their recorded fee; an audit entry is written.")
    @ApiResponse(responseCode = "200", description = "Fee rule updated")
    @ApiResponse(
            responseCode = "400",
            description = "Request body invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Fee rule not found (code FEE_RULE_NOT_FOUND)")
    @ApiResponse(
            responseCode = "409",
            description =
                    "A fee rule already exists for the service (code FEE_RULE_ALREADY_EXISTS)")
    @ApiResponse(
            responseCode = "422",
            description = "Invalid fee values or unknown service (code INVALID_FEE_RULE)")
    public FeeRuleDto updateFeeRule(
            Authentication authentication,
            @Parameter(
                            description = "Fee rule id to update",
                            example = "77777777-0000-4000-8000-000000000001")
                    @PathVariable
                    UUID id,
            @Valid @RequestBody FeeRuleRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        FeeRuleView updated =
                feeAdminService.updateFeeRule(
                        id, toCommand(request), actor.username(), actor.role());
        return FeeRuleDto.from(updated);
    }

    @PostMapping(
            path = "/promotions",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Create a promotion window",
            description =
                    "Creates a biller-level zero-fee promotion window. It takes effect immediately"
                            + " for quotes inside the window and an audit entry is written.")
    @ApiResponse(responseCode = "201", description = "Promotion created")
    @ApiResponse(
            responseCode = "400",
            description = "Request body invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(
            responseCode = "422",
            description = "Invalid promotion window or unknown biller (code INVALID_PROMOTION)")
    public ResponseEntity<PromotionDto> createPromotion(
            Authentication authentication, @Valid @RequestBody PromotionRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        Promotion created =
                feeAdminService.createPromotion(toCommand(request), actor.username(), actor.role());
        return ResponseEntity.status(HttpStatus.CREATED).body(PromotionDto.from(created));
    }

    @PutMapping(
            path = "/promotions/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Update a promotion window",
            description =
                    "Updates a promotion's biller, name, start/end window and active flag. The new"
                            + " window is used immediately for subsequent quotes and an audit entry"
                            + " is written.")
    @ApiResponse(responseCode = "200", description = "Promotion updated")
    @ApiResponse(
            responseCode = "400",
            description = "Request body invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(
            responseCode = "404",
            description = "Promotion not found (code PROMOTION_NOT_FOUND)")
    @ApiResponse(
            responseCode = "422",
            description = "Invalid promotion window or unknown biller (code INVALID_PROMOTION)")
    public PromotionDto updatePromotion(
            Authentication authentication,
            @Parameter(
                            description = "Promotion id to update",
                            example = "88888888-0000-4000-8000-000000000001")
                    @PathVariable
                    UUID id,
            @Valid @RequestBody PromotionRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        Promotion updated =
                feeAdminService.updatePromotion(
                        id, toCommand(request), actor.username(), actor.role());
        return PromotionDto.from(updated);
    }

    private static FeeRuleCommand toCommand(FeeRuleRequest request) {
        List<FeeTierCommand> tiers =
                request.tiers() == null
                        ? null
                        : request.tiers().stream()
                                .map(
                                        tier ->
                                                tier == null
                                                        ? null
                                                        : new FeeTierCommand(
                                                                tier.upTo(), tier.fee()))
                                .toList();
        return new FeeRuleCommand(
                request.serviceId(),
                request.type(),
                request.fixedAmount(),
                request.percentageRate(),
                request.minFee(),
                tiers,
                request.active(),
                request.reason());
    }

    private static PromotionCommand toCommand(PromotionRequest request) {
        return new PromotionCommand(
                request.billerId(),
                request.name(),
                request.startsAt(),
                request.endsAt(),
                request.active(),
                request.reason());
    }
}
