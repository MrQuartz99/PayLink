package com.paylink.payments.domain;

import com.paylink.catalog.InputFieldInfo;
import com.paylink.catalog.ServiceInfo;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Validates service availability, dynamic inquiry inputs, and bill amount bounds (FR-7, FR-8). */
public final class InputValidator {

    private InputValidator() {}

    public static String validateServiceAndInputs(ServiceInfo service, Map<String, String> inputs) {
        Objects.requireNonNull(service, "service must not be null");
        if (!service.billerActive() || !service.active()) {
            throw new BusinessRuleException(
                    "SERVICE_DISABLED",
                    "Service " + service.name() + " (" + service.billerCode() + ") is disabled");
        }
        Map<String, String> safeInputs = inputs == null ? Map.of() : inputs;
        String primaryAccount = null;

        for (InputFieldInfo field : service.inputFields()) {
            String value = safeInputs.get(field.name());
            boolean blank = value == null || value.isBlank();
            if (field.required() && blank) {
                throw new BusinessRuleException(
                        "INVALID_SERVICE_INPUT", "Missing required input field: " + field.name());
            }
            if (!blank && field.pattern() != null && !field.pattern().isBlank()) {
                if (!Pattern.matches(field.pattern(), value.trim())) {
                    throw new BusinessRuleException(
                            "INVALID_SERVICE_INPUT",
                            "Input field " + field.name() + " does not match expected format");
                }
            }
            if (!blank && primaryAccount == null) {
                primaryAccount = value.trim();
            }
        }

        if (primaryAccount == null && !safeInputs.isEmpty()) {
            primaryAccount = safeInputs.values().iterator().next().trim();
        }
        return primaryAccount == null || primaryAccount.isBlank() ? "N/A" : primaryAccount;
    }

    public static void validateAmountBounds(ServiceInfo service, Money amount) {
        Objects.requireNonNull(service, "service must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.isZero() || amount.isNegative()) {
            throw new BusinessRuleException(
                    "AMOUNT_OUT_OF_RANGE", "Bill amount must be positive: " + amount);
        }
        if (service.minAmount() != null && amount.isLessThan(service.minAmount())) {
            throw new BusinessRuleException(
                    "AMOUNT_OUT_OF_RANGE",
                    "Bill amount " + amount + " is below service minimum " + service.minAmount());
        }
        if (service.maxAmount() != null && amount.isGreaterThan(service.maxAmount())) {
            throw new BusinessRuleException(
                    "AMOUNT_OUT_OF_RANGE",
                    "Bill amount " + amount + " exceeds service maximum " + service.maxAmount());
        }
    }
}
