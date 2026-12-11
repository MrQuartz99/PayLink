package com.paylink.integration.aquaco;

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
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;

/** AquaCo adapter for its SOAP 1.1/XML API. */
@Component
public class AquaCoBillerGateway implements BillerGateway {

    private static final String SOAP_NS = "http://aquaco.eg/billing/v1";
    private final RestClient client;
    private final BillerResilienceExecutor resilience;

    public AquaCoBillerGateway(
            RestClient.Builder builder,
            IntegrationProperties properties,
            BillerResilienceExecutor resilience) {
        this.client =
                BillerHttpSupport.createClient(
                        builder, properties.biller("aquaco").baseUrl(), properties.billerTimeout());
        this.resilience = resilience;
    }

    @Override
    public String billerCode() {
        return "AQUACO";
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        String xml =
                AquaCoSoapSupport.request(
                        "InquireBill",
                        "InquiryRef",
                        request.inquiryRef(),
                        "ServiceCode",
                        request.serviceCode(),
                        "AccountNumber",
                        input(request.inputs(), "account_number", "accountNumber"));
        HttpResult response = execute(xml, "InquireBill");
        if (response.status() == 504 || response.body() == null || response.body().isBlank()) {
            throw new BillerUnavailableException("AquaCo timed out during inquiry");
        }
        if (response.status() >= 500 && !response.body().stripLeading().startsWith("<")) {
            throw new BillerUnavailableException("AquaCo is unavailable during inquiry");
        }
        Document document;
        try {
            document = AquaCoSoapSupport.parse(response.body());
        } catch (IllegalArgumentException exception) {
            if (response.status() >= 500) {
                throw new BillerUnavailableException(
                        "AquaCo returned an invalid server response during inquiry");
            }
            throw exception;
        }
        if (AquaCoSoapSupport.hasFault(document)) {
            String errorCode = AquaCoSoapSupport.value(document, "ErrorCode");
            if (errorCode == null || "AQU_INTERNAL_ERROR".equals(errorCode)) {
                throw new BillerUnavailableException(
                        "AquaCo returned a server fault during inquiry");
            }
            throw new BusinessRuleException(
                    mapErrorCode(errorCode),
                    valueOrDefault(
                            AquaCoSoapSupport.value(document, "Message"),
                            "AquaCo refused the inquiry"));
        }
        if (response.status() >= 500) {
            throw new BillerUnavailableException("AquaCo is unavailable during inquiry");
        }
        if (response.status() >= 400) {
            throw new BusinessRuleException("AQUACO_INQUIRY_REFUSED", "AquaCo refused the inquiry");
        }
        return new BillInquiryResponse(
                Money.of(required(document, "AmountDue")),
                required(document, "SubscriberName"),
                required(document, "BillerReference"));
    }

    @Override
    public BillPaymentResponse pay(BillPaymentRequest request) {
        String xml =
                AquaCoSoapSupport.request(
                        "PayBill",
                        "PaymentRef",
                        request.paymentRef(),
                        "ServiceCode",
                        request.serviceCode(),
                        "AccountNumber",
                        input(request.inputs(), "account_number", "accountNumber"),
                        "Amount",
                        request.amount().toJson(),
                        "Currency",
                        Money.DEFAULT_CURRENCY);
        return paymentResult(execute(xml, "PayBill"));
    }

    @Override
    public BillPaymentResponse queryStatus(String paymentRef) {
        String xml = AquaCoSoapSupport.request("GetPaymentStatus", "PaymentRef", paymentRef);
        return paymentResult(execute(xml, "GetPaymentStatus"));
    }

    private HttpResult execute(String xml, String operation) {
        return resilience.executeHttp(
                "aquaco",
                () ->
                        exchange(
                                client.post()
                                        .uri("/soap")
                                        .contentType(
                                                new MediaType(
                                                        "text", "xml", StandardCharsets.UTF_8))
                                        .accept(MediaType.TEXT_XML)
                                        .header("SOAPAction", "\"" + SOAP_NS + operation + "\"")
                                        .body(xml)),
                AquaCoBillerGateway::isFailureResponse);
    }

    private BillPaymentResponse paymentResult(HttpResult response) {
        if (response.status() == 504) {
            return BillerResponseMapper.noAnswer("BILLER_TIMEOUT", "AquaCo timed out");
        }
        if (response.body() == null || response.body().isBlank()) {
            return BillerResponseMapper.noAnswer(
                    "AQUACO_BILLER_UNAVAILABLE", "AquaCo did not answer");
        }
        if (response.status() >= 500 && !response.body().stripLeading().startsWith("<")) {
            return BillerResponseMapper.noAnswer(
                    "AQUACO_BILLER_UNAVAILABLE", "AquaCo is unavailable");
        }
        Document document;
        try {
            document = AquaCoSoapSupport.parse(response.body());
        } catch (IllegalArgumentException exception) {
            if (response.status() >= 500) {
                return BillerResponseMapper.noAnswer(
                        "AQUACO_BILLER_UNAVAILABLE", "AquaCo is unavailable");
            }
            throw exception;
        }
        String status = AquaCoSoapSupport.value(document, "Status");
        String reference = AquaCoSoapSupport.value(document, "BillerReference");
        String errorCode = AquaCoSoapSupport.value(document, "ErrorCode");
        String message = AquaCoSoapSupport.value(document, "Message");
        if (AquaCoSoapSupport.hasFault(document)) {
            if (errorCode == null || "AQU_INTERNAL_ERROR".equals(errorCode)) {
                return BillerResponseMapper.noAnswer(
                        "AQUACO_SERVER_FAULT", "AquaCo returned a SOAP fault");
            }
            return new BillPaymentResponse(
                    BillerOutcome.REFUSED,
                    reference,
                    mapErrorCode(errorCode),
                    valueOrDefault(message, "Payment refused by AquaCo"));
        }
        if (response.status() >= 500) {
            return BillerResponseMapper.noAnswer(
                    "AQUACO_BILLER_UNAVAILABLE", "AquaCo is unavailable");
        }
        if ("CONFIRMED".equalsIgnoreCase(status)) {
            return new BillPaymentResponse(
                    BillerOutcome.CONFIRMED, reference, null, "Payment confirmed");
        }
        if ("REFUSED".equalsIgnoreCase(status)) {
            return new BillPaymentResponse(
                    BillerOutcome.REFUSED,
                    reference,
                    mapErrorCode(errorCode),
                    valueOrDefault(message, "Payment refused by AquaCo"));
        }
        if (status == null) {
            return BillerResponseMapper.noAnswer(
                    "AQUACO_UNKNOWN_RESPONSE", "AquaCo returned no status");
        }
        return BillerResponseMapper.noAnswer(
                "AQUACO_UNKNOWN_RESPONSE", "AquaCo returned an unknown status");
    }

    private static String required(Document document, String field) {
        String value = AquaCoSoapSupport.value(document, field);
        if (value == null || value.isBlank()) {
            throw new BillerUnavailableException("AquaCo response is missing " + field);
        }
        return value;
    }

    private static String input(Map<String, String> inputs, String first, String second) {
        String value = inputs.get(first);
        if (value == null) value = inputs.get(second);
        return value == null ? "" : value;
    }

    private static String valueOrDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static boolean isFailureResponse(HttpResult response) {
        if (!BillerHttpSupport.isTransientFailure(response)) {
            return false;
        }
        if (response.status() < 500
                || response.body() == null
                || !response.body().stripLeading().startsWith("<")) {
            return true;
        }
        try {
            Document document = AquaCoSoapSupport.parse(response.body());
            if (!AquaCoSoapSupport.hasFault(document)) {
                return true;
            }
            String errorCode = AquaCoSoapSupport.value(document, "ErrorCode");
            // Documented AquaCo business refusals arrive as HTTP 500 SOAP Faults.
            return errorCode == null || "AQU_INTERNAL_ERROR".equals(errorCode);
        } catch (IllegalArgumentException exception) {
            return true;
        }
    }

    private static String mapErrorCode(String code) {
        if (code == null || code.isBlank()) {
            return "AQUACO_BILLER_REFUSED";
        }
        return switch (code) {
            case "AQU_INVALID_ACCOUNT" -> "INVALID_ACCOUNT";
            case "AQU_NO_OPEN_BILL" -> "NO_OUTSTANDING_BILL";
            case "AQU_AMOUNT_EXCEEDS_BILL" -> "AMOUNT_EXCEEDS_BILL";
            case "AQU_UNDER_MINIMUM" -> "AMOUNT_BELOW_MINIMUM";
            case "AQU_PAYMENT_NOT_FOUND" -> "PAYMENT_NOT_FOUND_AT_BILLER";
            default -> code;
        };
    }
}
