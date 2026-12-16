package com.paylink.payments.web;

import com.paylink.payments.InquiryCommand;
import com.paylink.payments.PayCommand;
import com.paylink.payments.PaymentResult;
import com.paylink.payments.application.PaymentOrchestrator;
import com.paylink.payments.application.PaymentReadService;
import com.paylink.payments.application.RefundService;
import com.paylink.payments.domain.BillInquiry;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Customer bill inquiry, payment execution, and payment history endpoints (FR-8 to FR-12). */
@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Bill inquiry, payment execution, and payment history")
public class PaymentController {

    private final PaymentOrchestrator paymentOrchestrator;
    private final PaymentReadService paymentReadService;
    private final RefundService refundService;

    public PaymentController(
            PaymentOrchestrator paymentOrchestrator,
            PaymentReadService paymentReadService,
            RefundService refundService) {
        this.paymentOrchestrator = paymentOrchestrator;
        this.paymentReadService = paymentReadService;
        this.refundService = refundService;
    }

    @PostMapping("/inquiries")
    @Operation(
            summary = "Inquire a bill and quote fee and total",
            description =
                    "Validates service availability and required inputs, queries the biller for"
                            + " the amount due, quotes the service fee, and returns an expiring"
                            + " inquiry without holding any funds (FR-8).")
    @ApiResponse(responseCode = "200", description = "Bill inquiry quoted")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "404", description = "Service not found")
    @ApiResponse(
            responseCode = "422",
            description = "Service disabled, invalid input, or out of range")
    @ApiResponse(responseCode = "503", description = "Biller unavailable")
    public BillInquiryResponseDto inquire(
            Authentication authentication, @Valid @RequestBody InquiryRequestDto request) {
        CurrentUser user = CurrentUser.from(authentication);
        BillInquiry inquiry =
                paymentOrchestrator.inquireDetails(
                        new InquiryCommand(
                                user.subjectId(), request.serviceId(), request.inputs()));
        return BillInquiryResponseDto.from(inquiry);
    }

    @PostMapping
    @Operation(
            summary = "Pay a bill from wallet",
            description =
                    "Executes an idempotent bill payment for a previously quoted inquiry (FR-9,"
                            + " FR-10, FR-12). Requires an Idempotency-Key header. Replaying the"
                            + " same key with the same payload returns the stored result; changing"
                            + " the payload returns HTTP 409.")
    @ApiResponse(responseCode = "201", description = "Payment processed or replayed")
    @ApiResponse(responseCode = "400", description = "Validation failed or missing Idempotency-Key")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "404", description = "Inquiry not found")
    @ApiResponse(
            responseCode = "409",
            description = "Idempotency-Key reused with different payload")
    @ApiResponse(responseCode = "422", description = "Inquiry expired or service disabled")
    public ResponseEntity<?> pay(
            Authentication authentication,
            HttpServletRequest servletRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PayRequestDto request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return badRequest(
                    servletRequest,
                    "IDEMPOTENCY_KEY_REQUIRED",
                    "Idempotency-Key header is required",
                    null);
        }

        CurrentUser user = CurrentUser.from(authentication);
        PaymentResult result =
                paymentOrchestrator.pay(
                        new PayCommand(request.inquiryId(), user.subjectId(), null),
                        idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(PaymentResultDto.from(result));
    }

    @GetMapping
    @Operation(
            summary = "List my payments",
            description =
                    "Returns a paginated list of the signed-in customer's payments, newest first.")
    @ApiResponse(responseCode = "200", description = "Payments page")
    @ApiResponse(responseCode = "400", description = "Invalid page or size")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    public ResponseEntity<?> listMyPayments(
            Authentication authentication,
            HttpServletRequest servletRequest,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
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
        CurrentUser user = CurrentUser.from(authentication);
        var summaries = paymentReadService.listForCustomer(user.subjectId(), page, size);
        return ResponseEntity.ok(PageResponse.from(summaries.map(PaymentSummaryDto::from)));
    }

    @GetMapping("/{ref}")
    @Operation(
            summary = "Get payment details and status timeline",
            description =
                    "Returns the payment summary and chronological status transition history for"
                            + " one of the signed-in customer's payments.")
    @ApiResponse(responseCode = "200", description = "Payment details returned")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "404", description = "Payment not found")
    public PaymentDetailDto getPayment(
            Authentication authentication, @PathVariable("ref") String reference) {
        CurrentUser user = CurrentUser.from(authentication);
        return PaymentDetailDto.from(
                paymentReadService.getForCustomer(user.subjectId(), reference));
    }

    @PostMapping("/{ref}/refunds")
    @Operation(
            summary = "Request a refund for a completed payment",
            description =
                    "Creates a separate PENDING RefundRequest for one of the signed-in customer's"
                            + " COMPLETED payments without changing the payment status (FR-27).")
    @ApiResponse(responseCode = "201", description = "Refund request created")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "404", description = "Payment not found")
    @ApiResponse(responseCode = "409", description = "Refund request already exists")
    @ApiResponse(responseCode = "422", description = "Payment is not in COMPLETED state")
    public ResponseEntity<RefundRequestDto> requestRefund(
            Authentication authentication,
            @PathVariable("ref") String reference,
            @Valid @RequestBody RefundReasonRequestDto request) {
        CurrentUser user = CurrentUser.from(authentication);
        RefundRequest created =
                refundService.requestRefund(user.subjectId(), reference, request.reason());
        return ResponseEntity.status(HttpStatus.CREATED).body(RefundRequestDto.from(created));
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
