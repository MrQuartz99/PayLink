package com.paylink.catalog.domain;

import com.paylink.shared.BusinessRuleException;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Domain layer value object (plain Java, no framework annotations): describes a single input field
 * required by a biller service and validates user-supplied values against its regex pattern.
 */
public record InputField(
        String name, String label, String pattern, boolean required, int position) {

    public InputField {
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(label, "label must not be null");
    }

    public void validate(String rawValue) {
        String trimmed = rawValue == null ? "" : rawValue.trim();
        if (required && trimmed.isEmpty()) {
            throw new BusinessRuleException(
                    "MISSING_INPUT_FIELD", "Missing required input field: " + name);
        }
        if (!trimmed.isEmpty() && pattern != null && !pattern.isBlank()) {
            if (!Pattern.matches(pattern, trimmed)) {
                throw new BusinessRuleException(
                        "INVALID_INPUT_FIELD",
                        "Invalid format for field " + name + " (" + label + ")");
            }
        }
    }
}
