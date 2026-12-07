package com.paylink.catalog.domain;

import com.paylink.shared.Money;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Domain layer entity (plain Java, no framework annotations): represents a biller service, its
 * allowed amount range, active state, and input field validation rules.
 */
public class BillerService {

    private final UUID id;
    private final UUID billerId;
    private final String billerCode;
    private final String code;
    private final String name;
    private final Money minAmount;
    private final Money maxAmount;
    private final boolean active;
    private final List<InputField> inputFields;

    public BillerService(
            UUID id,
            UUID billerId,
            String billerCode,
            String code,
            String name,
            Money minAmount,
            Money maxAmount,
            boolean active,
            List<InputField> inputFields) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.billerId = Objects.requireNonNull(billerId, "billerId must not be null");
        this.billerCode = Objects.requireNonNull(billerCode, "billerCode must not be null");
        this.code = Objects.requireNonNull(code, "code must not be null");
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.minAmount = Objects.requireNonNull(minAmount, "minAmount must not be null");
        this.maxAmount = Objects.requireNonNull(maxAmount, "maxAmount must not be null");
        this.active = active;
        this.inputFields = List.copyOf(inputFields);
    }

    public UUID id() {
        return id;
    }

    public UUID billerId() {
        return billerId;
    }

    public String billerCode() {
        return billerCode;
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

    public boolean active() {
        return active;
    }

    public List<InputField> inputFields() {
        return inputFields;
    }

    /** Validates all configured input fields against the submitted map. */
    public void validate(Map<String, String> inputs) {
        Map<String, String> safeInputs = inputs == null ? Map.of() : inputs;
        for (InputField field : inputFields) {
            field.validate(safeInputs.get(field.name()));
        }
    }
}
