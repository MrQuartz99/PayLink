package com.paylink.integration.netco;

import static com.paylink.integration.application.BillerHttpSupport.exchange;

import com.paylink.integration.BillInquiryRequest;
import com.paylink.integration.BillInquiryResponse;
import com.paylink.integration.BillPaymentRequest;
import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerGateway;
import com.paylink.integration.BillerOutcome;
import com.paylink.integration.BillerUnavailableException;
import com.paylink.integration.application.BillerHttpSupport;
import com.paylink.integration.application.BillerHttpSupport.HttpResult;
import com.paylink.integration.application.BillerResilienceExecutor;
import com.paylink.integration.application.BillerResponseMapper;
import com.paylink.integration.application.IntegrationProperties;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** NetCo adapter for REST inquiry plus CSV batch submission/status polling. */
@Component
public class NetCoBillerGateway implements BillerGateway {

    private final RestClient client;
    private final BillerResilienceExecutor resilience;
    private final ObjectMapper objectMapper;

    public NetCoBillerGateway(
            RestClient.Builder builder,
            IntegrationProperties properties,
            BillerResilienceExecutor resilience,
            ObjectMapper objectMapper) {
        this.client =
                BillerHttpSupport.createClient(
                        builder, properties.biller("netco").baseUrl(), properties.billerTimeout());
        this.resilience = resilience;
        this.objectMapper = objectMapper;
    }

    @Override
    public String billerCode() {
        return "NETCO";
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        String subscriberId = input(request.inputs(), "subscriber_id", "subscriberId");
        HttpResult response =
                execute(
                        () ->
                                exchange(
                                        client.post()
                                                .uri("/v1/subscribers/inquire")
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .accept(MediaType.APPLICATION_JSON)
                                                .body(
                                                        Map.of(
                                                                "inquiryRef", request.inquiryRef(),
                                                                "serviceCode",
                                                                        request.serviceCode(),
                                                                "subscriberId", subscriberId))));
        JsonNode body = json(response.body());
        if (response.status() >= 500) {
            throw new BillerUnavailableException("NetCo is unavailable during inquiry");
        }
        if (response.status() >= 400) {
            throw new BusinessRuleException(
                    mapErrorCode(BillerResponseMapper.text(body, "errorCode")),
                    message(body, "NetCo refused the inquiry"));
        }
        return new BillInquiryResponse(
                Money.of(required(body, "amountDue")),
                required(body, "customerName"),
                required(body, "billerReference"));
    }

    @Override
    public BillPaymentResponse pay(BillPaymentRequest request) {
        String csv =
                "payment_ref,service_code,subscriber_id,amount,currency,submitted_at\n"
                        + csvValue(request.paymentRef())
                        + ","
                        + csvValue(request.serviceCode())
                        + ","
                        + csvValue(input(request.inputs(), "subscriber_id", "subscriberId"))
                        + ","
                        + request.amount().toJson()
                        + ",EGP,"
                        + Instant.now()
                        + "\n";
        HttpResult response =
                execute(
                        () ->
                                exchange(
                                        client.post()
                                                .uri("/v1/batches/payments")
                                                .contentType(
                                                        new MediaType(
                                                                "text",
                                                                "csv",
                                                                StandardCharsets.UTF_8))
                                                .accept(MediaType.APPLICATION_JSON)
                                                .body(csv)));
        JsonNode body = json(response.body());
        if (response.status() == 202
                || "ACCEPTED".equalsIgnoreCase(BillerResponseMapper.text(body, "status"))) {
            return new BillPaymentResponse(
                    BillerOutcome.ACCEPTED_PENDING,
                    BillerResponseMapper.text(body, "batchId"),
                    null,
                    "Queued in NetCo CSV batch");
        }
        if (response.status() == 504) {
            return BillerResponseMapper.noAnswer(
                    "BILLER_TIMEOUT", "NetCo batch submission timed out");
        }
        if (response.status() >= 500) {
            return BillerResponseMapper.noAnswer(
                    "NETCO_BILLER_UNAVAILABLE", "NetCo batch endpoint is unavailable");
        }
        JsonNode rejectedRows = body.path("rejectedRows");
        JsonNode rejected =
                rejectedRows.isArray() && !rejectedRows.isEmpty() ? rejectedRows.get(0) : body;
        String code = BillerResponseMapper.text(rejected, "errorCode");
        return new BillPaymentResponse(
                BillerOutcome.REFUSED,
                BillerResponseMapper.text(body, "batchId"),
                mapErrorCode(code),
                message(rejected, "NetCo rejected the CSV row"));
    }

    @Override
    public BillPaymentResponse queryStatus(String paymentRef) {
        String encoded = URLEncoder.encode(paymentRef, StandardCharsets.UTF_8);
        HttpResult response =
                execute(
                        () ->
                                exchange(
                                        client.get()
                                                .uri("/v1/batches/results?paymentRef=" + encoded)
                                                .accept(new MediaType("text", "csv"))));
        if (response.status() == 404) {
            return new BillPaymentResponse(
                    BillerOutcome.REFUSED,
                    null,
                    "PAYMENT_NOT_FOUND_AT_BILLER",
                    "NetCo has no row for this payment reference");
        }
        if (response.status() == 504) {
            return BillerResponseMapper.noAnswer(
                    "BILLER_TIMEOUT", "NetCo batch status query timed out");
        }
        if (response.status() >= 500) {
            return BillerResponseMapper.noAnswer(
                    "NETCO_BILLER_UNAVAILABLE", "NetCo did not return a batch result");
        }
        String[] values = firstCsvRow(response.body());
        if (values.length < 9) {
            return BillerResponseMapper.noAnswer(
                    "NETCO_MALFORMED_RESULT", "NetCo returned an invalid CSV result");
        }
        String status = values[5].trim().toUpperCase();
        String errorCode = emptyToNull(values[6]);
        String message = emptyToNull(values[7]);
        String reference = emptyToNull(values[1]);
        return switch (status) {
            case "CONFIRMED" ->
                    new BillPaymentResponse(
                            BillerOutcome.CONFIRMED, reference, null, "Batch payment confirmed");
            case "PENDING" ->
                    new BillPaymentResponse(
                            BillerOutcome.ACCEPTED_PENDING,
                            reference,
                            null,
                            "Batch still awaiting processing");
            case "REFUSED", "FAILED" ->
                    new BillPaymentResponse(
                            BillerOutcome.REFUSED,
                            reference,
                            mapErrorCode(errorCode),
                            message == null ? "NetCo refused the payment" : message);
            default ->
                    BillerResponseMapper.noAnswer(
                            "NETCO_UNKNOWN_RESULT", "NetCo returned an unknown payment status");
        };
    }

    private HttpResult execute(Supplier<HttpResult> operation) {
        return resilience.executeHttp("netco", operation);
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body == null || body.isBlank() ? "{}" : body);
    }

    private static String mapErrorCode(String code) {
        if (code == null || code.isBlank()) {
            return "NETCO_BILLER_REFUSED";
        }
        return switch (code) {
            case "NET_INVALID_SUBSCRIBER" -> "INVALID_ACCOUNT";
            case "NET_AMOUNT_MISMATCH" -> "AMOUNT_MISMATCH";
            case "NET_BILL_ALREADY_PAID" -> "BILL_ALREADY_PAID";
            case "NET_PAYMENT_NOT_FOUND" -> "PAYMENT_NOT_FOUND_AT_BILLER";
            default -> code;
        };
    }

    private static String[] firstCsvRow(String csv) {
        if (csv == null) return new String[0];
        String[] lines = csv.split("\\R");
        if (lines.length < 2) return new String[0];
        return parseCsvLine(lines[1]);
    }

    private static String[] parseCsvLine(String line) {
        java.util.List<String> fields = new java.util.ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char current = line.charAt(i);
            if (current == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (current == ',' && !quoted) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(current);
            }
        }
        fields.add(field.toString());
        return fields.toArray(String[]::new);
    }

    private static String csvValue(String value) {
        String escaped = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private static String required(JsonNode body, String field) {
        String value = BillerResponseMapper.text(body, field);
        if (value == null || value.isBlank()) {
            throw new BillerUnavailableException("NetCo response is missing " + field);
        }
        return value;
    }

    private static String message(JsonNode body, String fallback) {
        String value = BillerResponseMapper.text(body, "message");
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String input(Map<String, String> inputs, String first, String second) {
        String value = inputs.get(first);
        if (value == null) value = inputs.get(second);
        return value == null ? "" : value;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
