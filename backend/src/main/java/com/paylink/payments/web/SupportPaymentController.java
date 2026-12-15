package com.paylink.payments.web;

import com.paylink.payments.PaymentStatus;
import com.paylink.payments.application.PaymentReadService;
import com.paylink.payments.application.RefundService;
import com.paylink.payments.domain.RefundRequest;
import com.paylink.shared.security.CurrentUser;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import com.paylink.shared.web.PageResponse;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Support payment search, event history, and refund approval/decline endpoints (FR-20, FR-27). */
@RestController
@RequestMapping("/api/v1/support/payments")
@Tag(
        name = "Support Payments",
        description = "Support payment lookup, history, and refund decision endpoints")
public class SupportPaymentController {

    private final PaymentReadService paymentReadService;
    private final RefundService refundService;

    public SupportPaymentController(
            PaymentReadService paymentReadService, RefundService refundService) {
        this.paymentReadService = paymentReadService;
        this.refundService = refundService;
    }

    @GetMapping
    @Operation(
            summary = "Search payments by reference, status, or biller",
            description =
                    "Returns a paginated list of payments matching the supplied filters (FR-20).")
    @ApiResponse(responseCode = "200", description = "Matching payments returned")
    @ApiResponse(responseCode = "400", description = "Invalid filter or pagination parameter")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    public ResponseEntity<?> search(
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String reference,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String billerCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PaymentStatus parsedStatus = null;
        if (status != null && !status.isBlank()) {
            try {
                parsedStatus = PaymentStatus.valueOf(status.trim());
            } catch (IllegalArgumentException ex) {
                return badRequest(
                        servletRequest,
                        "VALIDATION_FAILED",
                        "Request validation failed",
                        List.of(new ValidationError("status", "must be a valid PaymentStatus")));
            }
        }
        if (page < 0) {
            return badRequest(
                    servletRequest,
                    "VALIDATION_FAILED",
                    "Request validation failed",
                    List.of(new ValidationError("page", "must not be negative")));
        }
        if (size < 1) {
            return badRequest(
                    servletRequest,
                    "VALIDATION_FAILED",
                    "Request validation failed",
                    List.of(new ValidationError("size", "must be at least 1")));
        }
        var results =
                paymentReadService.searchForSupport(
                        reference, parsedStatus, billerCode, page, size);
        return ResponseEntity.ok(PageResponse.from(results.map(PaymentSummaryDto::from)));
    }

    @GetMapping("/{ref}")
    @Operation(
            summary = "Get payment details and full event history by reference",
            description =
                    "Returns full payment summary, refund request status, and chronological"
                            + " PaymentEvent records for support investigation (FR-20).")
    @ApiResponse(responseCode = "200", description = "Payment details returned")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Payment not found")
    public PaymentDetailDto getByReference(@PathVariable("ref") String reference) {
        return PaymentDetailDto.from(paymentReadService.getForSupport(reference));
    }

    @PostMapping("/{ref}/refunds/approve")
    @Operation(
            summary = "Approve a pending refund request",
            description =
                    "Approves the payment's PENDING RefundRequest, credits the original payer's"
                            + " wallet with a REFUND ledger entry, writes an audit entry, and keeps"
                            + " the payment status COMPLETED (FR-27).")
    @ApiResponse(responseCode = "200", description = "Refund request approved")
    @ApiResponse(responseCode = "400", description = "Reason missing or invalid")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Payment or refund request not found")
    @ApiResponse(responseCode = "409", description = "Refund request was already declined")
    public RefundRequestDto approveRefund(
            Authentication authentication,
            @PathVariable("ref") String reference,
            @Valid @RequestBody RefundReasonRequestDto request) {
        CurrentUser staff = CurrentUser.from(authentication);
        RefundRequest approved =
                refundService.approveRefund(
                        reference,
                        staff.username(),
                        staff.subjectId(),
                        staff.role(),
                        request.reason());
        return RefundRequestDto.from(approved);
    }

    @PostMapping("/{ref}/refunds/decline")
    @Operation(
            summary = "Decline a pending refund request",
            description =
                    "Declines the payment's PENDING RefundRequest without crediting the wallet and"
                            + " writes an audit entry (FR-27).")
    @ApiResponse(responseCode = "200", description = "Refund request declined")
    @ApiResponse(responseCode = "400", description = "Reason missing or invalid")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "SUPPORT or ADMIN role required")
    @ApiResponse(responseCode = "404", description = "Payment or refund request not found")
    @ApiResponse(responseCode = "409", description = "Refund request was already approved")
    public RefundRequestDto declineRefund(
            Authentication authentication,
            @PathVariable("ref") String reference,
            @Valid @RequestBody RefundReasonRequestDto request) {
        CurrentUser staff = CurrentUser.from(authentication);
        RefundRequest declined =
                refundService.declineRefund(
                        reference,
                        staff.username(),
                        staff.subjectId(),
                        staff.role(),
                        request.reason());
        return RefundRequestDto.from(declined);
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
