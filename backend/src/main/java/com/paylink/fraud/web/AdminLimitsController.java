package com.paylink.fraud.web;

import com.paylink.fraud.application.FraudAdminService;
import com.paylink.fraud.application.FraudAdminService.LimitsCommand;
import com.paylink.fraud.domain.FraudPolicy;
import com.paylink.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin endpoint for runtime fraud limits (FR-24): single-payment bounds, daily limits per
 * verification level and velocity thresholds. Updates apply immediately without a redeploy.
 */
@RestController
@RequestMapping("/api/v1/admin/limits")
@Tag(
        name = "Admin limits",
        description = "Runtime configuration of fraud transaction and velocity limits (FR-24)")
public class AdminLimitsController {

    private final FraudAdminService fraudAdminService;

    public AdminLimitsController(FraudAdminService fraudAdminService) {
        this.fraudAdminService = fraudAdminService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Get current fraud limits",
            description =
                    "Returns the effective single-payment bounds, daily limits for BASIC and"
                            + " VERIFIED customers, and velocity threshold/duration used by the"
                            + " fraud check chain.")
    @ApiResponse(responseCode = "200", description = "Effective fraud limits")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    public FraudLimitsDto getLimits() {
        return FraudLimitsDto.from(fraudAdminService.getLimits());
    }

    @PutMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Update fraud limits",
            description =
                    "Validates and persists new global transaction and velocity limits. The next"
                            + " fraud check and bill inquiry use them immediately; an audit entry"
                            + " records who changed them, when and why.")
    @ApiResponse(responseCode = "200", description = "Updated effective fraud limits")
    @ApiResponse(
            responseCode = "400",
            description = "Request body invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(
            responseCode = "422",
            description =
                    "Invalid limit values such as min > max, non-positive values or missing"
                            + " fields (code INVALID_LIMIT)")
    public FraudLimitsDto updateLimits(
            Authentication authentication, @Valid @RequestBody UpdateLimitsRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        FraudPolicy updated =
                fraudAdminService.updateLimits(
                        new LimitsCommand(
                                request.singlePaymentMin(),
                                request.singlePaymentMax(),
                                request.dailyLimitBasic(),
                                request.dailyLimitVerified(),
                                request.velocityWindowSeconds(),
                                request.velocityMaxPayments(),
                                request.velocityBlockMinutes(),
                                request.reason()),
                        actor.username(),
                        actor.role());
        return FraudLimitsDto.from(updated);
    }
}
