package com.paylink.notifications.web;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.application.NotificationReadService;
import com.paylink.shared.security.CurrentUser;
import com.paylink.shared.web.GlobalExceptionHandler.ValidationError;
import com.paylink.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Customer notification inbox (FR-22, FR-23): my SMS and push history, newest first. */
@RestController
@RequestMapping("/api/v1/notifications")
@Tag(
        name = "Notifications",
        description = "Payment notifications sent to the signed-in customer by SMS and push")
public class NotificationController {

    private final NotificationReadService notificationReadService;

    public NotificationController(NotificationReadService notificationReadService) {
        this.notificationReadService = notificationReadService;
    }

    @GetMapping
    @Operation(
            summary = "List my notifications",
            description =
                    "Newest first. Optionally filter by channel (SMS or PUSH). The phone number"
                            + " and provider errors are never returned.")
    @ApiResponse(responseCode = "200", description = "Notification page")
    @ApiResponse(responseCode = "400", description = "Invalid channel, page or size")
    @ApiResponse(responseCode = "401", description = "Authentication required")
    @ApiResponse(responseCode = "403", description = "CUSTOMER role required")
    public ResponseEntity<?> list(
            Authentication authentication,
            HttpServletRequest servletRequest,
            @RequestParam(required = false) String channel,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        NotificationChannel parsedChannel = null;
        if (channel != null) {
            try {
                parsedChannel = NotificationChannel.valueOf(channel);
            } catch (IllegalArgumentException e) {
                return badRequest(
                        servletRequest,
                        "VALIDATION_FAILED",
                        "Request validation failed",
                        List.of(new ValidationError("channel", "must be SMS or PUSH")));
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
        var deliveries =
                notificationReadService.listForCustomer(
                        CurrentUser.from(authentication).subjectId(), parsedChannel, page, size);
        return ResponseEntity.ok(PageResponse.from(deliveries.map(NotificationDto::from)));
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
        detail.setProperty("errors", errors);
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(detail);
    }
}
