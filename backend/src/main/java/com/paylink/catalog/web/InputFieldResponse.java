package com.paylink.catalog.web;

import com.paylink.catalog.InputFieldInfo;

/** Web inbound DTO representing a required or optional input field on a service. */
public record InputFieldResponse(String name, String label, String pattern, boolean required) {

    public static InputFieldResponse from(InputFieldInfo info) {
        return new InputFieldResponse(info.name(), info.label(), info.pattern(), info.required());
    }
}
