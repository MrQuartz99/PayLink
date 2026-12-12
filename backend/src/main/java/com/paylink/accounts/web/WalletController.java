package com.paylink.accounts.web;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.application.TopUpService;
import com.paylink.accounts.application.WalletReadService;
import com.paylink.accounts.application.WalletSummaryInfo;
import com.paylink.shared.Money;
import com.paylink.shared.security.CurrentUser;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import com.paylink.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Wallet endpoints for the signed-in customer (FR-3 summary/ledger added with this controller). */
@RestController
@RequestMapping("/api/v1/wallets/me")
@Tag(name = "Accounts", description = "Registration and wallet endpoints for customers")
public class WalletController {

    /** Idempotency-Key column is VARCHAR(64) (V9). */
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 64;

    private final TopUpService topUpService;
    private final WalletReadService walletReadService;

    public WalletController(TopUpService topUpService, WalletReadService walletReadService) {
        this.topUpService = topUpService;
        this.walletReadService = walletReadService;
    }

    @GetMapping
    @Operation(
            summary = "Get my wallet summary",
            description = "Available/held balances (ledger sums) and my verification level.")
    @ApiResponse(responseCode = "200", description = "Wallet summary")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "CUSTOMER role required")
    @ApiResponse(responseCode = "404", description = "Wallet not found")
    public WalletSummaryDto summary(Authentication authentication) {
        WalletSummaryInfo info =
                walletReadService.summary(CurrentUser.from(authentication).subjectId());
        return WalletSummaryDto.of(info.balance(), info.level());
    }

    @GetMapping("/ledger")
    @Operation(
            summary = "List my ledger history",
            description =
                    "Newest first, optionally filtered by entry type. Amounts are always"
                            + " positive; signedDirection carries the sign.")
    @ApiResponse(responseCode = "200", description = "Ledger page")
    @ApiResponse(responseCode = "400", description = "Invalid type, page or size")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "CUSTOMER role required")
    public ResponseEntity<?> ledger(
            Authentication authentication,
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        LedgerEntryType parsedType = null;
        if (type != null) {
            try {
                parsedType = LedgerEntryType.valueOf(type);
            } catch (IllegalArgumentException e) {
                return badRequest(
                        servletRequest,
                        "VALIDATION_FAILED",
                        "Request validation failed",
                        List.of(new ValidationError("type", "must be a LedgerEntryType")));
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
        var entries =
                walletReadService.ledger(
                        CurrentUser.from(authentication).subjectId(), parsedType, page, size);
        return ResponseEntity.ok(PageResponse.from(entries.map(LedgerEntryDto::from)));
    }

    @PostMapping("/top-ups")
    @Operation(
            summary = "Top up the wallet by simulated card",
            description =
                    "Credits the wallet once per Idempotency-Key. Replaying the same key with"
                            + " the same amount returns the current summary without crediting"
                            + " twice.")
    @ApiResponse(responseCode = "201", description = "Top-up credited (or replayed)")
    @ApiResponse(responseCode = "400", description = "Validation failed or missing idempotency key")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "CUSTOMER role required")
    @ApiResponse(responseCode = "409", description = "Idempotency key reused with another amount")
    @ApiResponse(
            responseCode = "422",
            description = "Amount out of range, card declined, or account blocked")
    public ResponseEntity<?> topUp(
            Authentication authentication,
            HttpServletRequest servletRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TopUpRequest request) {
        // Header problems are returned directly as ProblemDetail: throwing would hit the
        // shared GlobalExceptionHandler catch-all (highest precedence), which maps unknown
        // exceptions to 500. Verified by TopUpApiTest.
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
                                    "Idempotency-Key", "must be at most 64 characters")));
        }
        CurrentUser currentUser = CurrentUser.from(authentication);
        WalletSummaryInfo outcome =
                topUpService.topUp(
                        currentUser.subjectId(),
                        idempotencyKey,
                        Money.of(new BigDecimal(request.amount())));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(WalletSummaryDto.of(outcome.balance(), outcome.level()));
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
