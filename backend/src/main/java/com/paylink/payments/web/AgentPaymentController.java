package com.paylink.payments.web;

import com.paylink.payments.InquiryCommand;
import com.paylink.payments.PayCommand;
import com.paylink.payments.PaymentResult;
import com.paylink.payments.application.PaymentOrchestrator;
import com.paylink.payments.application.PaymentReadService;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.shared.security.CurrentUser;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Agent terminal bill inquiry and payment endpoints with 40% commission on completion (FR-17). */
@RestController
@RequestMapping("/api/v1/agent/payments")
@Tag(name = "Agent Payments", description = "Agent bill inquiry and payment endpoints (AGENT role)")
public class AgentPaymentController {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 80;

    private final PaymentOrchestrator paymentOrchestrator;
    private final PaymentReadService paymentReadService;

    public AgentPaymentController(
            PaymentOrchestrator paymentOrchestrator, PaymentReadService paymentReadService) {
        this.paymentOrchestrator = paymentOrchestrator;
        this.paymentReadService = paymentReadService;
    }

    @PostMapping("/inquiries")
    @Operation(
            summary = "Inquire a bill on behalf of a customer",
            description =
                    "Quotes the bill amount, fee, and total for a customer at an agent terminal"
                            + " without holding funds (FR-8, FR-17).")
    @ApiResponse(responseCode = "200", description = "Bill inquiry quoted")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "AGENT role required")
    public BillInquiryResponseDto inquire(@Valid @RequestBody AgentInquiryRequestDto request) {
        BillInquiry inquiry =
                paymentOrchestrator.inquireDetails(
                        new InquiryCommand(
                                request.customerId(), request.serviceId(), request.inputs()));
        return BillInquiryResponseDto.from(inquiry);
    }

    @PostMapping
    @Operation(
            summary = "Pay a bill on behalf of a customer",
            description =
                    "Executes an idempotent bill payment funded from the agent's wallet. Credits"
                            + " the configured 40% commission only once the payment reaches"
                            + " COMPLETED (FR-17).")
    @ApiResponse(responseCode = "201", description = "Agent payment processed or replayed")
    @ApiResponse(responseCode = "400", description = "Validation failed or missing Idempotency-Key")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "AGENT role required")
    @ApiResponse(
            responseCode = "409",
            description = "Idempotency-Key reused with different payload")
    public ResponseEntity<?> pay(
            Authentication authentication,
            HttpServletRequest servletRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody AgentPayRequestDto request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return badRequest(
                    servletRequest,
                    "IDEMPOTENCY_KEY_REQUIRED",
                    "Idempotency-Key header is required",
                    null);
        }
        if (idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            return badRequest(
                    servletRequest,
                    "VALIDATION_FAILED",
                    "Request validation failed",
                    List.of(
                            new ValidationError(
                                    "Idempotency-Key",
                                    "must be at most "
                                            + MAX_IDEMPOTENCY_KEY_LENGTH
                                            + " characters")));
        }

        CurrentUser agent = CurrentUser.from(authentication);
        PaymentResult result =
                paymentOrchestrator.pay(
                        new PayCommand(
                                request.inquiryId(), request.customerId(), agent.subjectId()),
                        idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        AgentPaymentReceiptDto.from(
                                paymentReadService.getAgentReceipt(result.reference())));
    }

    private ResponseEntity<ProblemDetail> badRequest(
            HttpServletRequest servletRequest,
            String code,
            String message,
            List<ValidationError> errors) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, message);
        detail.setTitle("Bad Request");
        detail.setInstance(URI.create(servletRequest.getRequestURI()));
        detail.setProperty("code", code);
        if (errors != null) {
            detail.setProperty("errors", errors);
        }
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(detail);
    }
}
