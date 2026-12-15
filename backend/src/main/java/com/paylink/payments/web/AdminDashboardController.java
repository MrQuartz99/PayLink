package com.paylink.payments.web;

import com.paylink.payments.application.AdminDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin daily payment and financial totals endpoint (FR-28). */
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@Tag(name = "Admin Dashboard", description = "Daily payment, fee, commission, and failure totals")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;

    public AdminDashboardController(AdminDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    @Operation(
            summary = "Get daily payment and financial totals",
            description =
                    "Returns total payments, service fees earned, agent commissions paid, failure"
                            + " counts, and per-biller breakdown for the requested UTC business"
                            + " date (defaults to today) (FR-28).")
    @ApiResponse(responseCode = "200", description = "Daily totals returned")
    @ApiResponse(responseCode = "400", description = "Invalid date format (expected YYYY-MM-DD)")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    public AdminDashboardTotalsDto dailyTotals(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate date) {
        return AdminDashboardTotalsDto.from(dashboardService.dailyTotals(date));
    }
}
