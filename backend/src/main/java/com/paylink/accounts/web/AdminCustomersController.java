package com.paylink.accounts.web;

import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.application.CustomerAdminService;
import com.paylink.accounts.application.CustomerVerification;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import com.paylink.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin/support customer endpoints (FR-2): search and verification upgrade. */
@RestController
@RequestMapping("/api/v1/admin/customers")
@Tag(name = "Admin customers", description = "Customer search and verification for admin/support")
public class AdminCustomersController {

    private final CustomerAdminService customerAdminService;
    private final CustomerVerification customerVerification;

    public AdminCustomersController(
            CustomerAdminService customerAdminService, CustomerVerification customerVerification) {
        this.customerAdminService = customerAdminService;
        this.customerVerification = customerVerification;
    }

    @GetMapping
    @Operation(
            summary = "Search customers",
            description =
                    "Case-insensitive contains on name, phone or email, optional level filter,"
                            + " newest first.")
    @ApiResponse(responseCode = "200", description = "Customer page")
    @ApiResponse(responseCode = "400", description = "Invalid level, page or size")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN or SUPPORT role required")
    public ResponseEntity<?> listCustomers(
            HttpServletRequest servletRequest,
            @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) String level,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        VerificationLevel parsedLevel = null;
        if (level != null) {
            try {
                parsedLevel = VerificationLevel.valueOf(level);
            } catch (IllegalArgumentException e) {
                return badRequest(
                        servletRequest,
                        List.of(new ValidationError("level", "must be BASIC or VERIFIED")));
            }
        }
        if (page < 0) {
            return badRequest(
                    servletRequest, List.of(new ValidationError("page", "must not be negative")));
        }
        if (size < 1) {
            return badRequest(
                    servletRequest, List.of(new ValidationError("size", "must be at least 1")));
        }
        var pageResult = customerAdminService.list(query, parsedLevel, page, size);
        return ResponseEntity.ok(PageResponse.from(pageResult.map(CustomerSummaryDto::from)));
    }

    @PostMapping("/{id}/verification")
    @Operation(
            summary = "Verify a customer",
            description =
                    "Upgrades BASIC to VERIFIED and audits the action exactly once. Verifying"
                            + " an already verified customer returns it unchanged.")
    @ApiResponse(responseCode = "200", description = "Customer after verification")
    @ApiResponse(responseCode = "400", description = "Reason missing or invalid")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN or SUPPORT role required")
    @ApiResponse(responseCode = "404", description = "Customer not found")
    public CustomerSummaryDto verify(
            @PathVariable UUID id, @Valid @RequestBody VerificationRequest request) {
        return CustomerSummaryDto.from(customerVerification.verify(id, request.reason()));
    }

    // Same direct-ProblemDetail pattern as WalletController: the shared catch-all handler
    // would map a thrown validation exception to 500.
    private ResponseEntity<ProblemDetail> badRequest(
            HttpServletRequest servletRequest, List<ValidationError> errors) {
        ProblemDetail detail =
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.BAD_REQUEST, "Request validation failed");
        detail.setTitle("Bad Request");
        detail.setInstance(URI.create(servletRequest.getRequestURI()));
        detail.setProperty("code", "VALIDATION_FAILED");
        detail.setProperty("errors", errors);
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(detail);
    }
}
