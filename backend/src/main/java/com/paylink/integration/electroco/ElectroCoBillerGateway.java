package com.paylink.integration.electroco;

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
import com.paylink.integration.application.IntegrationProperties;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** ElectroCo v2 adapter: signed REST/JSON with integer piaster amounts. */
@Component
public class ElectroCoBillerGateway implements BillerGateway {

    private static final String INQUIRE_PATH = "/v2/bills/inquire";
    private static final String PAY_PATH = "/v2/bills/pay";
    private static final String STATUS_PATH_PREFIX = "/v2/bills/payments/";

    private final RestClient client;
    private final BillerResilienceExecutor resilience;
    private final ObjectMapper objectMapper;
    private final ElectroCoRequestSigner signer;

    public ElectroCoBillerGateway(
            RestClient.Builder builder,
            IntegrationProperties properties,
            BillerResilienceExecutor resilience,
            ObjectMapper objectMapper,
            @Value("${paylink.integration.billers.electroco.api-secret}") String apiSecret) {
        this.client =
                BillerHttpSupport.createClient(
                        builder,
                        properties.biller("electroco").baseUrl(),
                        properties.billerTimeout());
        this.resilience = resilience;
        this.objectMapper = objectMapper;
        this.signer = new ElectroCoRequestSigner(apiSecret);
    }

    @Override
    public String billerCode() {
        return "ELECTROCO";
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("request_id", request.inquiryRef());
        payload.put("service_code", request.serviceCode());
        payload.put("meter_id", input(request.inputs(), "meter_number", "meterNumber"));

        HttpResult response = post(INQUIRE_PATH, payload);
        JsonNode body = json(response.body());
        if (response.status() >= 500) {
            throw new BillerUnavailableException("ElectroCo is unavailable during inquiry");
        }
        if (response.status() >= 400) {
            throw new BusinessRuleException(
                    mapErrorCode(text(body, "error_code")),
                    message(body, "ElectroCo refused the inquiry"));
        }

        return new BillInquiryResponse(
                moneyFromPiasters(body, "amount_due_piasters"),
                required(body, "customer_name"),
                required(body, "biller_reference"));
    }

    @Override
    public BillPaymentResponse pay(BillPaymentRequest request) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("payment_reference", request.paymentRef());
        payload.put("service_code", request.serviceCode());
        payload.put("meter_id", input(request.inputs(), "meter_number", "meterNumber"));
        payload.put("amount_piasters", toPiasters(request.amount()));
        return payment(post(PAY_PATH, payload));
    }

    @Override
    public BillPaymentResponse queryStatus(String paymentRef) {
        String encoded =
                UriUtils.encodePathSegment(paymentRef, java.nio.charset.StandardCharsets.UTF_8);
        String path = STATUS_PATH_PREFIX + encoded;
        String timestamp = Instant.now().toString();
        String signature = signer.sign(timestamp, "GET", path, "");

        HttpResult response =
                execute(
                        () ->
                                exchange(
                                        client.get()
                                                .uri(path)
                                                .header("X-ElectroCo-Timestamp", timestamp)
                                                .header("X-ElectroCo-Signature", signature)
                                                .accept(MediaType.APPLICATION_JSON)));
        return payment(response);
    }

    private HttpResult post(String path, Map<String, String> payload) {
        String rawBody = writeJson(payload);
        String timestamp = Instant.now().toString();
        String signature = signer.sign(timestamp, "POST", path, rawBody);
        return execute(
                () ->
                        exchange(
                                client.post()
                                        .uri(path)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .accept(MediaType.APPLICATION_JSON)
                                        .header("X-ElectroCo-Timestamp", timestamp)
                                        .header("X-ElectroCo-Signature", signature)
                                        .body(rawBody)));
    }

    private HttpResult execute(Supplier<HttpResult> operation) {
        return resilience.executeHttp("electroco", operation);
    }

    private BillPaymentResponse payment(HttpResult response) {
        JsonNode body = json(response.body());
        String status = value(body, "status").toUpperCase(Locale.ROOT);
        String reference = text(body, "biller_reference");
        String code = text(body, "error_code");
        String message = text(body, "message");

        if (response.status() == 409 || isDuplicateReference(code)) {
            return noAnswer(
                    "DUPLICATE_BILLER_REF",
                    defaultMessage(message, "Biller reference already exists; query its status"));
        }
        if (response.status() == 504) {
            return noAnswer("BILLER_TIMEOUT", defaultMessage(message, "Biller timed out"));
        }
        if ("CONFIRMED".equals(status) || "SUCCESS".equals(status)) {
            return new BillPaymentResponse(
                    BillerOutcome.CONFIRMED,
                    reference,
                    null,
                    defaultMessage(message, "Payment confirmed"));
        }
        if ("ACCEPTED".equals(status) || "PENDING".equals(status)) {
            return new BillPaymentResponse(
                    BillerOutcome.ACCEPTED_PENDING,
                    reference,
                    null,
                    defaultMessage(message, "Payment accepted and pending"));
        }
        if ("REFUSED".equals(status) || "FAILED".equals(status) || response.status() == 404) {
            return refused(reference, code, message);
        }
        if (response.status() >= 500 || response.status() == 429 || response.status() == 408) {
            return noAnswer("BILLER_UNAVAILABLE", defaultMessage(message, "Biller did not answer"));
        }
        if (response.status() >= 400) {
            return refused(reference, code, message);
        }
        return noAnswer("UNKNOWN_BILLER_RESPONSE", "Biller returned an unknown response");
    }

    private BillPaymentResponse refused(String reference, String code, String message) {
        return new BillPaymentResponse(
                BillerOutcome.REFUSED,
                reference,
                mapErrorCode(code),
                defaultMessage(message, "Payment refused by ElectroCo"));
    }

    private static BillPaymentResponse noAnswer(String code, String message) {
        return new BillPaymentResponse(BillerOutcome.NO_ANSWER, null, code, message);
    }

    private String writeJson(Map<String, String> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize ElectroCo v2 request", exception);
        }
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body == null || body.isBlank() ? "{}" : body);
    }

    private static Money moneyFromPiasters(JsonNode body, String field) {
        String piasters = required(body, field);
        if (!piasters.matches("\\d+")) {
            throw new BillerUnavailableException("ElectroCo response contains an invalid " + field);
        }
        try {
            return Money.of(new BigDecimal(piasters).movePointLeft(2));
        } catch (NumberFormatException exception) {
            throw new BillerUnavailableException("ElectroCo response contains an invalid " + field);
        }
    }

    private static String toPiasters(Money amount) {
        return amount.amount().movePointRight(2).toBigIntegerExact().toString();
    }

    private static String required(JsonNode body, String field) {
        String value = text(body, field);
        if (value == null || value.isBlank()) {
            throw new BillerUnavailableException("ElectroCo response is missing " + field);
        }
        return value;
    }

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static String value(JsonNode body, String field) {
        String value = text(body, field);
        return value == null ? "" : value;
    }

    private static String message(JsonNode body, String fallback) {
        return defaultMessage(text(body, "message"), fallback);
    }

    private static String defaultMessage(String actual, String fallback) {
        return actual == null || actual.isBlank() ? fallback : actual;
    }

    private static boolean isDuplicateReference(String code) {
        return "ELC_DUPLICATE_REF".equals(code);
    }

    private static String mapErrorCode(String code) {
        if (code == null || code.isBlank()) {
            return "ELECTROCO_BILLER_REFUSED";
        }
        return switch (code) {
            case "ELC_INVALID_METER" -> "INVALID_ACCOUNT";
            case "ELC_NO_OUTSTANDING_BILL" -> "NO_OUTSTANDING_BILL";
            case "ELC_AMOUNT_MISMATCH" -> "AMOUNT_MISMATCH";
            case "ELC_AMOUNT_EXCEEDS_BILL" -> "AMOUNT_EXCEEDS_BILL";
            case "ELC_BILL_ALREADY_PAID" -> "BILL_ALREADY_PAID";
            case "ELC_PAYMENT_NOT_FOUND" -> "PAYMENT_NOT_FOUND_AT_BILLER";
            case "ELC_DUPLICATE_REF" -> "DUPLICATE_BILLER_REF";
            case "ELC_INVALID_SIGNATURE" -> "INVALID_BILLER_SIGNATURE";
            case "ELC_INVALID_REQUEST" -> "INVALID_BILLER_REQUEST";
            default -> code;
        };
    }

    private static String input(Map<String, String> inputs, String first, String second) {
        String value = inputs.get(first);
        if (value == null) value = inputs.get(second);
        return value == null ? "" : value;
    }
}
