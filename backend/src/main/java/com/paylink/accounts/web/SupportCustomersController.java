package com.paylink.accounts.web;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Support customer block/unblock endpoints (FR-21). They delegate to the accounts module's public
 * {@link CustomerService} API, which persists the block and publishes the audit event.
 */
@RestController
@RequestMapping("/api/v1/support/customers")
@Tag(
        name = "Support Customers",
        description = "Block and unblock customer accounts with an audited reason (FR-21)")
public class SupportCustomersController {

    private final CustomerService customerService;

    public SupportCustomersController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping(
            path = "/{customerId}/block",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Block a customer account",
            description =
                    "Indefinitely blocks the customer with a required reason, records an audit entry"
                            + " (who, when, why), and makes every subsequent payment or top-up fail"
                            + " with an account-blocked reason (FR-21).")
    @ApiResponse(responseCode = "200", description = "Customer blocked")
    @ApiResponse(
            responseCode = "400",
            description = "Reason missing, blank or invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Customer not found (code CUSTOMER_NOT_FOUND)")
    public CustomerBlockStatusDto block(
            Authentication authentication,
            @Parameter(
                            description = "Customer id to block",
                            example = "33333333-0000-4000-8000-000000000001")
                    @PathVariable
                    UUID customerId,
            @Valid @RequestBody CustomerBlockRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        CustomerProfile profile =
                customerService.block(customerId, request.reason(), actor.username(), actor.role());
        return CustomerBlockStatusDto.from(profile);
    }

    @PostMapping(
            path = "/{customerId}/unblock",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Unblock a customer account",
            description =
                    "Lifts an active block with a required reason, records an audit entry (who,"
                            + " when, why), and lets the customer initiate payments again (FR-21).")
    @ApiResponse(responseCode = "200", description = "Customer unblocked")
    @ApiResponse(
            responseCode = "400",
            description = "Reason missing, blank or invalid (code VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Customer not found (code CUSTOMER_NOT_FOUND)")
    public CustomerBlockStatusDto unblock(
            Authentication authentication,
            @Parameter(
                            description = "Customer id to unblock",
                            example = "33333333-0000-4000-8000-000000000001")
                    @PathVariable
                    UUID customerId,
            @Valid @RequestBody CustomerBlockRequest request) {
        CurrentUser actor = CurrentUser.from(authentication);
        CustomerProfile profile =
                customerService.unblock(
                        customerId, request.reason(), actor.username(), actor.role());
        return CustomerBlockStatusDto.from(profile);
    }
}
