package com.paylink.catalog.web;

import com.paylink.catalog.domain.ServiceDefinition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** One input field of a service create/update request (FR-6). */
public record InputFieldRequest(
        @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{1,39}$") String name,
        @NotBlank @Size(max = 100) String label,
        @Size(max = 200) String pattern,
        boolean required) {

    public ServiceDefinition.Field toField() {
        return new ServiceDefinition.Field(name, label, pattern, required);
    }
}
