package com.paylink.catalog.web;

import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.application.CatalogAdminService;
import com.paylink.catalog.domain.ServiceDefinition;
import com.paylink.shared.Money;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import com.paylink.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Biller and service admin endpoints (FR-6, FR-7): {@code /api/v1/admin/billers/**}, ADMIN only via
 * the existing security rule. Every change publishes one {@code AdminActionPerformed} (see {@link
 * CatalogAdminService}); disabling keeps history and blocks new inquiries through the payments
 * module's existing {@code SERVICE_DISABLED} check.
 *
 * <p>The list query parameters are taken as {@link String} and validated by hand (as {@code
 * AdminCustomersController} does), so a bad value is a 400 {@code VALIDATION_FAILED} with {@code
 * errors[]} rather than Spring's {@code BAD_REQUEST} for a typed parameter.
 */
@RestController
@RequestMapping("/api/v1/admin/billers")
@Tag(
        name = "Admin billers",
        description = "Create and edit billers and their services (FR-6, FR-7)")
public class AdminCatalogController {

    private final CatalogAdminService catalogAdminService;

    public AdminCatalogController(CatalogAdminService catalogAdminService) {
        this.catalogAdminService = catalogAdminService;
    }

    @GetMapping
    @Operation(
            summary = "List billers for administration",
            description =
                    "Optional query (case-insensitive contains on name or code), category and"
                            + " active filters; sorted by name, then id.")
    @ApiResponse(responseCode = "200", description = "Biller page")
    @ApiResponse(responseCode = "400", description = "Invalid category, active, page or size")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    public ResponseEntity<?> listBillers(
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String active,
            @RequestParam(defaultValue = "0") String page,
            @RequestParam(defaultValue = "20") String size) {
        List<ValidationError> errors = new ArrayList<>();
        BillerCategory parsedCategory = parseCategory(errors, category);
        Boolean parsedActive = parseActive(errors, active);
        Integer parsedPage = parseIntParam(errors, "page", page, 0);
        Integer parsedSize = parseIntParam(errors, "size", size, 20);
        if (parsedPage != null && parsedPage < 0) {
            errors.add(new ValidationError("page", "must not be negative"));
        }
        if (parsedSize != null && parsedSize < 1) {
            errors.add(new ValidationError("size", "must be at least 1"));
        }
        if (!errors.isEmpty()) {
            return badRequest(servletRequest, errors);
        }
        var pageResult =
                catalogAdminService.listBillers(
                        query, parsedCategory, parsedActive, parsedPage, parsedSize);
        return ResponseEntity.ok(PageResponse.from(pageResult.map(AdminBillerDto::from)));
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get one biller with all its services",
            description = "Includes disabled services; services are never deleted.")
    @ApiResponse(responseCode = "200", description = "Biller detail")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Biller not found (BILLER_NOT_FOUND)")
    public AdminBillerDetailDto getBiller(@PathVariable UUID id) {
        return AdminBillerDetailDto.from(catalogAdminService.getBiller(id));
    }

    @PostMapping
    @Operation(summary = "Create a biller")
    @ApiResponse(responseCode = "201", description = "Biller created")
    @ApiResponse(responseCode = "400", description = "Validation failed (VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(
            responseCode = "409",
            description = "Duplicate biller code (DUPLICATE_BILLER_CODE)")
    public ResponseEntity<?> createBiller(
            HttpServletRequest servletRequest, @Valid @RequestBody CreateBillerRequest request) {
        List<ValidationError> errors = new ArrayList<>();
        BillerCategory category = parseCategory(errors, request.category());
        if (!errors.isEmpty()) {
            return badRequest(servletRequest, errors);
        }
        var detail =
                catalogAdminService.createBiller(
                        request.code(), request.name(), category, request.reason());
        return ResponseEntity.status(HttpStatus.CREATED).body(AdminBillerDetailDto.from(detail));
    }

    @PatchMapping("/{id}")
    @Operation(
            summary = "Update a biller",
            description =
                    "Every field optional except reason; a PATCH that changes nothing is a no-op")
    @ApiResponse(responseCode = "200", description = "Biller after the update")
    @ApiResponse(responseCode = "400", description = "Validation failed (VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Biller not found (BILLER_NOT_FOUND)")
    public ResponseEntity<?> updateBiller(
            HttpServletRequest servletRequest,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateBillerRequest request) {
        List<ValidationError> errors = new ArrayList<>();
        BillerCategory category = parseCategory(errors, request.category());
        if (!errors.isEmpty()) {
            return badRequest(servletRequest, errors);
        }
        return ResponseEntity.ok(
                AdminBillerDetailDto.from(
                        catalogAdminService.updateBiller(
                                id, request.name(), category, request.active(), request.reason())));
    }

    @PostMapping("/{id}/services")
    @Operation(summary = "Add a service to a biller")
    @ApiResponse(responseCode = "201", description = "Biller with the new service")
    @ApiResponse(responseCode = "400", description = "Validation failed (VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Biller not found (BILLER_NOT_FOUND)")
    @ApiResponse(
            responseCode = "409",
            description = "Duplicate service code (DUPLICATE_SERVICE_CODE)")
    @ApiResponse(
            responseCode = "422",
            description = "Invalid service definition (INVALID_SERVICE_DEFINITION)")
    public ResponseEntity<AdminBillerDetailDto> createService(
            @PathVariable UUID id, @Valid @RequestBody UpsertServiceRequest request) {
        var detail =
                catalogAdminService.createService(
                        id,
                        request.code(),
                        request.name(),
                        Money.of(request.minAmount()),
                        Money.of(request.maxAmount()),
                        toFields(request.inputFields()),
                        request.reason());
        return ResponseEntity.status(HttpStatus.CREATED).body(AdminBillerDetailDto.from(detail));
    }

    @PatchMapping("/{id}/services/{serviceId}")
    @Operation(
            summary = "Update a service of a biller",
            description =
                    "Every field optional except reason; inputFields, if sent, replaces the whole"
                            + " list. The code cannot change.")
    @ApiResponse(responseCode = "200", description = "Biller after the update")
    @ApiResponse(responseCode = "400", description = "Validation failed (VALIDATION_FAILED)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(
            responseCode = "404",
            description = "Service not found for this biller (SERVICE_NOT_FOUND)")
    @ApiResponse(
            responseCode = "422",
            description = "Invalid service definition (INVALID_SERVICE_DEFINITION)")
    public AdminBillerDetailDto updateService(
            @PathVariable UUID id,
            @PathVariable UUID serviceId,
            @Valid @RequestBody UpdateServiceRequest request) {
        return AdminBillerDetailDto.from(
                catalogAdminService.updateService(
                        id,
                        serviceId,
                        request.name(),
                        request.minAmount() != null ? Money.of(request.minAmount()) : null,
                        request.maxAmount() != null ? Money.of(request.maxAmount()) : null,
                        request.inputFields() != null ? toFields(request.inputFields()) : null,
                        request.active(),
                        request.reason()));
    }

    private List<ServiceDefinition.Field> toFields(List<InputFieldRequest> fields) {
        return fields.stream().map(InputFieldRequest::toField).toList();
    }

    private BillerCategory parseCategory(List<ValidationError> errors, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return BillerCategory.valueOf(raw.trim());
        } catch (IllegalArgumentException e) {
            errors.add(
                    new ValidationError(
                            "category", "must be ELECTRICITY, WATER, MOBILE_TOPUP or INTERNET"));
            return null;
        }
    }

    private Boolean parseActive(List<ValidationError> errors, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        errors.add(new ValidationError("active", "must be true or false"));
        return null;
    }

    private Integer parseIntParam(
            List<ValidationError> errors, String field, String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            errors.add(new ValidationError(field, "must be an integer"));
            return null;
        }
    }

    // Same direct-ProblemDetail pattern as AdminCustomersController.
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
