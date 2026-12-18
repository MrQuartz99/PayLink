package com.paylink.accounts.web;

import com.paylink.accounts.application.CustomerAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agent customer lookup (FR-17, issue #90). The agent inquiry and payment take a customer id, but
 * an agent at a shop only knows the phone the customer gives them.
 */
@RestController
@RequestMapping("/api/v1/agent/customers")
@Tag(name = "Agent Customers", description = "Find the customer an agent is paying for (FR-17)")
public class AgentCustomersController {

    private final CustomerAdminService customerAdminService;

    public AgentCustomersController(CustomerAdminService customerAdminService) {
        this.customerAdminService = customerAdminService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "Find a customer by phone",
            description =
                    "Returns the customer's id and name so the agent can run an inquiry and pay on"
                            + " their behalf (FR-17).")
    @ApiResponse(responseCode = "200", description = "Customer found")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "AGENT role required")
    @ApiResponse(
            responseCode = "404",
            description = "No customer with this phone (code CUSTOMER_NOT_FOUND)")
    public AgentCustomerDto findByPhone(
            @Parameter(description = "Customer phone number", example = "01000000001") @RequestParam
                    String phone) {
        return AgentCustomerDto.from(customerAdminService.findByPhone(phone));
    }
}
