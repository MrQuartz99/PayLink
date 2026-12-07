package com.paylink.catalog.web;

import com.paylink.catalog.CatalogService;
import com.paylink.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Web inbound adapter (REST controller): exposes catalog read endpoints over HTTP using {@link
 * CatalogService} and maps public DTOs to web response envelopes.
 */
@RestController
@RequestMapping("/api/v1/billers")
@Tag(name = "Catalog", description = "Biller and service catalog endpoints")
public class BillerController {

    private final CatalogService catalogService;

    public BillerController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @Operation(
            summary = "List active billers and services",
            description =
                    "Returns all active billers, each with only its active services, amount bounds,"
                            + " and required input fields.")
    @ApiResponse(responseCode = "200", description = "Active billers returned")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    public PageResponse<BillerResponse> listActiveBillers() {
        List<BillerResponse> items =
                catalogService.activeBillers().stream().map(BillerResponse::from).toList();
        return PageResponse.of(items);
    }
}
