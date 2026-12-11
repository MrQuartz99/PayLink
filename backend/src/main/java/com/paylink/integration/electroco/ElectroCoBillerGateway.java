package com.paylink.integration.electroco;

import static com.paylink.integration.application.BillerHttpSupport.exchange;
import static com.paylink.integration.application.BillerHttpSupport.jsonPost;

import com.paylink.integration.BillInquiryRequest;
import com.paylink.integration.BillInquiryResponse;
import com.paylink.integration.BillPaymentRequest;
import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerGateway;
import com.paylink.integration.BillerUnavailableException;
import com.paylink.integration.application.BillerHttpSupport.HttpResult;
import com.paylink.integration.application.BillerResilienceExecutor;
import com.paylink.integration.application.BillerResponseMapper;
import com.paylink.integration.application.IntegrationProperties;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** ElectroCo v1 adapter: synchronous REST/JSON. */
@Component
public class ElectroCoBillerGateway implements BillerGateway {

    private final RestClient client;
    private final BillerResilienceExecutor resilience;
    private final ObjectMapper objectMapper;

    public ElectroCoBillerGateway(
            RestClient.Builder builder,
            IntegrationProperties properties,
            BillerResilienceExecutor resilience,
            ObjectMapper objectMapper) {
        this.client =
                com.paylink.integration.application.BillerHttpSupport.createClient(
                        builder,
                        properties.biller("electroco").baseUrl(),
                        properties.billerTimeout());
        this.resilience = resilience;
        this.objectMapper = objectMapper;
    }

    @Override
    public String billerCode() {
        return "ELECTROCO";
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("inquiryRef", request.inquiryRef());
        payload.put("serviceCode", request.serviceCode());
        payload.put("meterNumber", input(request.inputs(), "meter_number", "meterNumber"));

        HttpResult response =
                execute(() -> exchange(jsonPost(client, "/v1/bills/inquire").body(payload)));
        JsonNode body = json(response.body());
        if (response.status() >= 500) {
            throw new BillerUnavailableException("ElectroCo is unavailable during inquiry");
        }
        if (response.status() >= 400) {
            throw new BusinessRuleException(
                    mapErrorCode(BillerResponseMapper.text(body, "errorCode")),
                    message(body, "ElectroCo refused the inquiry"));
        }
        return new BillInquiryResponse(
                Money.of(required(body, "amountDue")),
                required(body, "customerName"),
                required(body, "billerReference"));
    }

    @Override
    public BillPaymentResponse pay(BillPaymentRequest request) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("paymentRef", request.paymentRef());
        payload.put("serviceCode", request.serviceCode());
        payload.put("meterNumber", input(request.inputs(), "meter_number", "meterNumber"));
        payload.put("amount", request.amount().toJson());
        payload.put("currency", Money.DEFAULT_CURRENCY);
        HttpResult response =
                execute(() -> exchange(jsonPost(client, "/v1/bills/pay").body(payload)));
        return BillerResponseMapper.payment(
                json(response.body()),
                response.status(),
                ElectroCoBillerGateway::mapErrorCode,
                ElectroCoBillerGateway::isDuplicateReference);
    }

    @Override
    public BillPaymentResponse queryStatus(String paymentRef) {
        String encoded =
                UriUtils.encodePathSegment(paymentRef, java.nio.charset.StandardCharsets.UTF_8);
        HttpResult response =
                execute(
                        () ->
                                exchange(
                                        client.get()
                                                .uri("/v1/bills/payments/" + encoded)
                                                .accept(
                                                        org.springframework.http.MediaType
                                                                .APPLICATION_JSON)));
        return BillerResponseMapper.payment(
                json(response.body()),
                response.status(),
                ElectroCoBillerGateway::mapErrorCode,
                ElectroCoBillerGateway::isDuplicateReference);
    }

    private HttpResult execute(Supplier<HttpResult> operation) {
        return resilience.executeHttp("electroco", operation);
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body == null || body.isBlank() ? "{}" : body);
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
            default -> code;
        };
    }

    private static String required(JsonNode body, String field) {
        String value = BillerResponseMapper.text(body, field);
        if (value == null || value.isBlank()) {
            throw new BillerUnavailableException("ElectroCo response is missing " + field);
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
}
