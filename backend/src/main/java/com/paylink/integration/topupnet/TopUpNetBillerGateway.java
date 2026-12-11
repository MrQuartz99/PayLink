package com.paylink.integration.topupnet;

import static com.paylink.integration.application.BillerHttpSupport.exchange;
import static com.paylink.integration.application.BillerHttpSupport.jsonPost;

import com.paylink.integration.BillInquiryRequest;
import com.paylink.integration.BillInquiryResponse;
import com.paylink.integration.BillPaymentRequest;
import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerGateway;
import com.paylink.integration.BillerUnavailableException;
import com.paylink.integration.application.BillerHttpSupport;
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

/** TopUpNet adapter. Payment submission is asynchronous and completes through a signed callback. */
@Component
public class TopUpNetBillerGateway implements BillerGateway {

    private final RestClient client;
    private final BillerResilienceExecutor resilience;
    private final ObjectMapper objectMapper;
    private final String callbackUrl;

    public TopUpNetBillerGateway(
            RestClient.Builder builder,
            IntegrationProperties properties,
            BillerResilienceExecutor resilience,
            ObjectMapper objectMapper) {
        IntegrationProperties.BillerEndpoint endpoint = properties.biller("topupnet");
        this.client =
                BillerHttpSupport.createClient(
                        builder, endpoint.baseUrl(), properties.billerTimeout());
        this.callbackUrl = endpoint.callbackUrl();
        this.resilience = resilience;
        this.objectMapper = objectMapper;
    }

    @Override
    public String billerCode() {
        return "TOPUPNET";
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("inquiryRef", request.inquiryRef());
        payload.put("serviceCode", request.serviceCode());
        payload.put("phoneNumber", input(request.inputs(), "phone_number", "phoneNumber"));
        String amount = request.inputs().getOrDefault("amount", "50.00");
        payload.put("amount", amount);

        HttpResult response =
                execute(() -> exchange(jsonPost(client, "/v1/topups/validate").body(payload)));
        JsonNode body = json(response.body());
        if (response.status() >= 500) {
            throw new BillerUnavailableException("TopUpNet is unavailable during inquiry");
        }
        if (response.status() >= 400 || !body.path("eligible").asBoolean(true)) {
            throw new BusinessRuleException(
                    mapErrorCode(BillerResponseMapper.text(body, "errorCode")),
                    message(body, "TopUpNet rejected this number"));
        }
        return new BillInquiryResponse(
                Money.of(required(body, "amountDue")),
                required(body, "subscriberName"),
                required(body, "billerReference"));
    }

    @Override
    public BillPaymentResponse pay(BillPaymentRequest request) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("paymentRef", request.paymentRef());
        payload.put("serviceCode", request.serviceCode());
        payload.put("phoneNumber", input(request.inputs(), "phone_number", "phoneNumber"));
        payload.put("amount", request.amount().toJson());
        payload.put("currency", Money.DEFAULT_CURRENCY);
        payload.put("callbackUrl", callbackUrl);
        HttpResult response = execute(() -> exchange(jsonPost(client, "/v1/topups").body(payload)));
        return BillerResponseMapper.payment(
                json(response.body()),
                response.status(),
                TopUpNetBillerGateway::mapErrorCode,
                code -> false);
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
                                                .uri("/v1/topups/" + encoded)
                                                .accept(
                                                        org.springframework.http.MediaType
                                                                .APPLICATION_JSON)));
        return BillerResponseMapper.payment(
                json(response.body()),
                response.status(),
                TopUpNetBillerGateway::mapErrorCode,
                code -> false);
    }

    private HttpResult execute(Supplier<HttpResult> operation) {
        return resilience.executeHttp("topupnet", operation);
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body == null || body.isBlank() ? "{}" : body);
    }

    static String mapErrorCode(String code) {
        if (code == null || code.isBlank()) {
            return "TOPUPNET_BILLER_REFUSED";
        }
        return switch (code) {
            case "TOP_INVALID_MSISDN" -> "INVALID_ACCOUNT";
            case "TOP_UNSUPPORTED_AMOUNT" -> "INVALID_AMOUNT";
            case "TOP_CARRIER_REJECTED" -> "CARRIER_REJECTED";
            case "TOP_PAYMENT_NOT_FOUND" -> "PAYMENT_NOT_FOUND_AT_BILLER";
            default -> code;
        };
    }

    private static String required(JsonNode body, String field) {
        String value = BillerResponseMapper.text(body, field);
        if (value == null || value.isBlank()) {
            throw new BillerUnavailableException("TopUpNet response is missing " + field);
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
