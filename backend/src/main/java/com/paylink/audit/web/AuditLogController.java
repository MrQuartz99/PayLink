package com.paylink.audit.web;

import com.paylink.audit.application.AuditQueryService;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import com.paylink.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only audit log endpoint (FR-25, plan section 1.2): {@code GET /api/v1/admin/audit-logs}.
 * There is deliberately no write, update or delete endpoint. ADMIN only, via the existing {@code
 * /api/v1/admin/**} security rule.
 *
 * <p>Query parameters are taken as {@link String} and validated by hand (as {@code
 * AdminCustomersController} does for {@code level}/{@code size}), so a bad value becomes a 400
 * {@code VALIDATION_FAILED} with {@code errors[]} instead of Spring's {@code BAD_REQUEST} for a
 * typed parameter that fails to parse.
 */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@Tag(name = "Audit", description = "Read-only audit log search (FR-25)")
public class AuditLogController {

    private final AuditQueryService auditQueryService;

    public AuditLogController(AuditQueryService auditQueryService) {
        this.auditQueryService = auditQueryService;
    }

    @GetMapping
    @Operation(
            summary = "Search the audit log",
            description =
                    "All filters optional and combined with AND; from/to are inclusive UTC days"
                            + " (yyyy-MM-dd). Newest first. Read-only.")
    @ApiResponse(responseCode = "200", description = "Audit log page")
    @ApiResponse(responseCode = "400", description = "Invalid page, size or date range")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    public ResponseEntity<?> listAuditLogs(
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") String page,
            @RequestParam(defaultValue = "20") String size) {
        List<ValidationError> errors = new ArrayList<>();
        Integer parsedPage = parseIntParam(errors, "page", page, 0);
        Integer parsedSize = parseIntParam(errors, "size", size, 20);
        if (parsedPage != null && parsedPage < 0) {
            errors.add(new ValidationError("page", "must not be negative"));
        }
        if (parsedSize != null && parsedSize < 1) {
            errors.add(new ValidationError("size", "must be at least 1"));
        }
        LocalDate parsedFrom = parseDateParam(errors, "from", from);
        LocalDate parsedTo = parseDateParam(errors, "to", to);
        if (parsedFrom != null && parsedTo != null && parsedFrom.isAfter(parsedTo)) {
            errors.add(new ValidationError("from", "must be a date on or before \"to\""));
        }
        if (!errors.isEmpty()) {
            return badRequest(servletRequest, errors);
        }
        var pageResult =
                auditQueryService.search(
                        blankToNull(entityType),
                        blankToNull(entityId),
                        blankToNull(actor),
                        blankToNull(action),
                        parsedFrom,
                        parsedTo,
                        parsedPage,
                        parsedSize);
        return ResponseEntity.ok(PageResponse.from(pageResult.map(AuditLogDto::from)));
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

    private LocalDate parseDateParam(List<ValidationError> errors, String field, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            errors.add(new ValidationError(field, "must be a date in yyyy-MM-dd format"));
            return null;
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // Same direct-ProblemDetail pattern as AdminCustomersController: the shared catch-all handler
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
