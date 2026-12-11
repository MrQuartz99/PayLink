package com.paylink.integration.application;

import com.paylink.integration.BillPaymentResponse;
import com.paylink.integration.BillerOutcome;
import java.util.function.Function;
import java.util.function.Predicate;
import tools.jackson.databind.JsonNode;

/** Shared outcome handling; each adapter supplies its own refusal and duplicate mappings. */
public final class BillerResponseMapper {

    private BillerResponseMapper() {}

    public static BillPaymentResponse payment(
            JsonNode body,
            int httpStatus,
            Function<String, String> errorCodeMapper,
            Predicate<String> duplicateReference) {
        String status = body.path("status").asText("").toUpperCase();
        String reference = text(body, "billerReference");
        String code = text(body, "errorCode");
        String message = text(body, "message");

        if (httpStatus == 409 || duplicateReference.test(code)) {
            return noAnswer(
                    "DUPLICATE_BILLER_REF",
                    defaultMessage(message, "Biller reference already exists; query its status"));
        }
        if (httpStatus == 504) {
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
        if ("REFUSED".equals(status) || "FAILED".equals(status) || httpStatus == 404) {
            return refused(reference, errorCodeMapper, code, message);
        }
        if (httpStatus >= 500 || httpStatus == 429 || httpStatus == 408) {
            return noAnswer("BILLER_UNAVAILABLE", defaultMessage(message, "Biller did not answer"));
        }
        if (httpStatus >= 400) {
            return refused(reference, errorCodeMapper, code, message);
        }
        return noAnswer("UNKNOWN_BILLER_RESPONSE", "Biller returned an unknown response");
    }

    public static BillPaymentResponse noAnswer(String code, String message) {
        return new BillPaymentResponse(BillerOutcome.NO_ANSWER, null, code, message);
    }

    public static String text(JsonNode body, String key) {
        JsonNode value = body.get(key);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static BillPaymentResponse refused(
            String reference,
            Function<String, String> errorCodeMapper,
            String code,
            String message) {
        return new BillPaymentResponse(
                BillerOutcome.REFUSED,
                reference,
                errorCodeMapper.apply(code),
                defaultMessage(message, "Payment refused by biller"));
    }

    private static String defaultMessage(String actual, String fallback) {
        return actual == null || actual.isBlank() ? fallback : actual;
    }
}
