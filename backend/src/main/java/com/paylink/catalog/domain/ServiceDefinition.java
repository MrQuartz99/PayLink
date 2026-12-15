package com.paylink.catalog.domain;

import com.paylink.shared.Money;
import java.util.List;

/**
 * Domain rule object for biller service writes (plan F8): a service definition is only valid when
 * {@code minAmount > 0}, {@code maxAmount >= minAmount}, input field names are unique and
 * well-formed, and every field pattern compiles. Violations throw {@code BusinessRuleException}
 * with code {@code INVALID_SERVICE_DEFINITION} naming the offending field (HTTP 422; the web
 * layer's bean validation catches plain formats first as 400).
 *
 * <p>This is the write model only. The existing {@link BillerService} stays the read model behind
 * {@code CatalogService.activeBillers()}/{@code getService}; {@code CatalogAdminService} builds a
 * {@code ServiceDefinition} to validate a change, then maps it onto the JPA entities.
 */
public final class ServiceDefinition {

    /** One input field of a service definition, as sent by an admin. */
    public record Field(String name, String label, String pattern, boolean required) {}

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

    /** Creates a validated definition. Skeleton: validation lands in the next commit (TDD). */
    public static ServiceDefinition define(
            String code, String name, Money minAmount, Money maxAmount, List<Field> inputFields) {
        throw new UnsupportedOperationException("ServiceDefinition.define is not implemented yet");
    }

    /** Returns a copy with a new name. Skeleton until the TDD green commit. */
    public ServiceDefinition withName(String name) {
        throw new UnsupportedOperationException("withName is not implemented yet");
    }

    /** Returns a copy with new amount bounds. Skeleton until the TDD green commit. */
    public ServiceDefinition withAmounts(Money minAmount, Money maxAmount) {
        throw new UnsupportedOperationException("withAmounts is not implemented yet");
    }

    /** Returns a copy with replaced input fields. Skeleton until the TDD green commit. */
    public ServiceDefinition withInputFields(List<Field> inputFields) {
        throw new UnsupportedOperationException("withInputFields is not implemented yet");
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
}
