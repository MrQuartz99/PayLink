package com.paylink.accounts.web;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.application.CustomerRegistration;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer-facing account endpoints (FR-1 registration; admin endpoints live in
 * AdminCustomersController).
 */
@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Accounts", description = "Registration and wallet endpoints for customers")
public class CustomerController {

    private final CustomerRegistration customerRegistration;

    public CustomerController(CustomerRegistration customerRegistration) {
        this.customerRegistration = customerRegistration;
    }

    @PostMapping
    @Operation(
            summary = "Register a customer",
            description =
                    "Creates a BASIC customer with a zero-balance wallet. The phone number"
                            + " becomes the login username.")
    @ApiResponse(responseCode = "201", description = "Customer registered")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "409", description = "Duplicate phone or email")
    public ResponseEntity<RegisteredCustomerDto> register(
            @Valid @RequestBody RegisterCustomerRequest request) {
        CustomerRegistration.Registered registered =
                customerRegistration.register(
                        request.fullName(), request.phone(), request.email(), request.password());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        new RegisteredCustomerDto(
                                registered.customerId(),
                                registered.walletId(),
                                VerificationLevel.BASIC));
    }
}
