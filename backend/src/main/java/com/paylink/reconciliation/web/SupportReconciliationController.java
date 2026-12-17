package com.paylink.reconciliation.web;

import com.paylink.audit.AdminActionPerformed;
import com.paylink.reconciliation.ReconciliationReportView;
import com.paylink.reconciliation.ReconciliationService;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.NotFoundException;
import com.paylink.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Support endpoints for reviewing daily reconciliation reports and importing settlement CSVs
 * (FR-26).
 */
@RestController
@RequestMapping("/api/v1/support/reconciliation")
@Tag(
        name = "Support Reconciliation",
        description = "Daily settlement reconciliation reports and CSV import endpoints")
public class SupportReconciliationController {

    private final ReconciliationService reconciliationService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public SupportReconciliationController(
            ReconciliationService reconciliationService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.reconciliationService = reconciliationService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @GetMapping(path = "/reports", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "List reconciliation reports",
            description =
                    "Returns daily reconciliation reports filtered optionally by business date and"
                            + " biller code (FR-26).")
    @ApiResponse(responseCode = "200", description = "Reconciliation reports returned")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    public List<ReconciliationReportView> listReports(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate businessDate,
            @RequestParam(required = false) String billerCode) {
        return reconciliationService.findReports(businessDate, billerCode);
    }

    @GetMapping(path = "/reports/{reportId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Get a reconciliation report by ID",
            description = "Returns the reconciliation report and all recorded differences (FR-26).")
    @ApiResponse(responseCode = "200", description = "Reconciliation report returned")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Report not found")
    public ReconciliationReportView getReport(@PathVariable UUID reportId) {
        return reconciliationService
                .findReportById(reportId)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "RECONCILIATION_REPORT_NOT_FOUND",
                                        "Reconciliation report not found: " + reportId));
    }

    @PostMapping(
            path = "/import",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Import a biller settlement CSV",
            description =
                    "Parses the uploaded settlement CSV for a biller and business date, compares"
                            + " against PayLink payments, and records discrepancies without"
                            + " mutating payment state (FR-26, Hard Case 7).")
    @ApiResponse(responseCode = "200", description = "Reconciliation report generated")
    @ApiResponse(responseCode = "400", description = "Missing or malformed request parameters")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(
            responseCode = "409",
            description = "Settlement file already reconciled for this biller and business date")
    @ApiResponse(responseCode = "422", description = "Invalid or empty settlement CSV")
    public ReconciliationReportView importSettlementCsv(
            Authentication authentication,
            @RequestParam String billerCode,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate businessDate,
            @RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV", "Uploaded settlement CSV file must not be empty");
        }
        String fileName =
                file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()
                        ? file.getOriginalFilename()
                        : billerCode + "-" + businessDate + ".csv";
        ReconciliationReportView report;
        try (InputStream in = file.getInputStream()) {
            report = reconciliationService.reconcile(billerCode, businessDate, fileName, in);
        } catch (IOException ex) {
            throw new BusinessRuleException(
                    "INVALID_SETTLEMENT_CSV", "Could not read uploaded file: " + ex.getMessage());
        }
        CurrentUser actor = CurrentUser.from(authentication);
        eventPublisher.publishEvent(
                new AdminActionPerformed(
                        actor.username(),
                        actor.role(),
                        "RECONCILIATION_IMPORTED",
                        "RECONCILIATION_REPORT",
                        report.id().toString(),
                        "Imported settlement file " + fileName + " for " + report.billerCode(),
                        clock.instant()));
        return report;
    }
}
