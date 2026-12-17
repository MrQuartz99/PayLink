package com.paylink.catalog.domain;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Domain rule object for biller service writes (plan F8): a service definition is only valid when
 * the service name is 2 to 80 characters after trimming, {@code minAmount > 0}, {@code maxAmount >=
 * minAmount}, input field names are unique and well-formed, and every field pattern compiles.
 * Violations throw {@code BusinessRuleException} with code {@code INVALID_SERVICE_DEFINITION}
 * naming the offending field (HTTP 422; the web layer's bean validation catches plain formats first
 * as 400).
 *
 * <p>This is the write model only. The existing {@link BillerService} stays the read model behind
 * {@code CatalogService.activeBillers()}/{@code getService}; {@code CatalogAdminService} builds a
 * {@code ServiceDefinition} to validate a change, then maps it onto the JPA entities.
 */
public final class ServiceDefinition {

    /** One input field of a service definition, as sent by an admin. */
    public record Field(String name, String label, String pattern, boolean required) {}

    private static final String ERROR_CODE = "INVALID_SERVICE_DEFINITION";
    private static final Pattern FIELD_NAME = Pattern.compile("^[a-z][a-z0-9_]{1,39}$");
    private static final int MIN_NAME_LENGTH = 2;
    private static final int MAX_NAME_LENGTH = 80;
    private static final int MAX_PATTERN_LENGTH = 200;

    private final String code;
    private final String name;
    private final Money minAmount;
    private final Money maxAmount;
    private final List<Field> inputFields;

    private ServiceDefinition(
            String code, String name, Money minAmount, Money maxAmount, List<Field> inputFields) {
        this.code = code;
        this.name = name;
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.inputFields = inputFields;
    }

    /** Creates a validated definition; see the class docs for the rules enforced. */
    public static ServiceDefinition define(
            String code, String name, Money minAmount, Money maxAmount, List<Field> inputFields) {
        validateName(name);
        validateAmounts(minAmount, maxAmount);
        validateInputFields(inputFields);
        return new ServiceDefinition(code, name, minAmount, maxAmount, List.copyOf(inputFields));
    }

    /** Returns a copy with a new name, revalidated after trimming. */
    public ServiceDefinition withName(String name) {
        validateName(name);
        return new ServiceDefinition(code, name, minAmount, maxAmount, inputFields);
    }

    /** Returns a copy with new amount bounds, revalidated as a pair. */
    public ServiceDefinition withAmounts(Money minAmount, Money maxAmount) {
        validateAmounts(minAmount, maxAmount);
        return new ServiceDefinition(code, name, minAmount, maxAmount, inputFields);
    }

    /** Returns a copy with replaced input fields, revalidated as a whole list. */
    public ServiceDefinition withInputFields(List<Field> inputFields) {
        validateInputFields(inputFields);
        return new ServiceDefinition(code, name, minAmount, maxAmount, List.copyOf(inputFields));
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public Money minAmount() {
        return minAmount;
    }

    public Money maxAmount() {
        return maxAmount;
    }

    public List<Field> inputFields() {
        return inputFields;
    }

    /**
     * The web layer's {@code @Size} counts the raw string, so a name of spaces (or one letter
     * padded with spaces) would pass it and trim to blank/short; the trimmed length is what counts,
     * here as the backstop behind bean validation.
     */
    private static void validateName(String name) {
        if (name == null
                || name.trim().length() < MIN_NAME_LENGTH
                || name.trim().length() > MAX_NAME_LENGTH) {
            throw invalid(
                    "name must be "
                            + MIN_NAME_LENGTH
                            + " to "
                            + MAX_NAME_LENGTH
                            + " characters after trimming");
        }
    }

    private static void validateAmounts(Money minAmount, Money maxAmount) {
        if (minAmount == null) {
            throw invalid("minAmount must not be null");
        }
        if (!minAmount.isGreaterThan(Money.zero())) {
            throw invalid("minAmount must be greater than 0.00");
        }
        if (maxAmount == null) {
            throw invalid("maxAmount must not be null");
        }
        if (maxAmount.isLessThan(minAmount)) {
            throw invalid("maxAmount must be greater than or equal to minAmount");
        }
    }

    private static void validateInputFields(List<Field> inputFields) {
        if (inputFields == null) {
            throw invalid("inputFields must not be null");
        }
        Set<String> seenNames = new HashSet<>();
        for (Field field : inputFields) {
            validateField(field);
            if (!seenNames.add(field.name())) {
                throw invalid("duplicate input field name '" + field.name() + "'");
            }
        }
    }

    private static void validateField(Field field) {
        if (field.name() == null || !FIELD_NAME.matcher(field.name()).matches()) {
            throw invalid("invalid input field name '" + field.name() + "'");
        }
        if (field.label() == null || field.label().isBlank()) {
            throw invalid("input field '" + field.name() + "' label must not be blank");
        }
        validatePattern(field);
    }

    private static void validatePattern(Field field) {
        String pattern = field.pattern();
        if (pattern == null) {
            return;
        }
        if (pattern.length() > MAX_PATTERN_LENGTH) {
            throw invalid(
                    "input field '"
                            + field.name()
                            + "' pattern must be at most "
                            + MAX_PATTERN_LENGTH
                            + " characters");
        }
        try {
            Pattern.compile(pattern);
        } catch (PatternSyntaxException e) {
            throw invalid(
                    "input field '"
                            + field.name()
                            + "' pattern does not compile: "
                            + e.getDescription());
        }
    }

    private static BusinessRuleException invalid(String message) {
        return new BusinessRuleException(ERROR_CODE, message);
    }
}
