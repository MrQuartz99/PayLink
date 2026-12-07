package com.paylink.catalog;

/** Public API DTO describing a required or optional input field for a biller service. */
public record InputFieldInfo(String name, String label, String pattern, boolean required) {}
