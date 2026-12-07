package com.paylink.integration;

import java.util.Map;

/** Request passed to {@link BillerGateway#inquire(BillInquiryRequest)}. */
public record BillInquiryRequest(
        String inquiryRef, String serviceCode, Map<String, String> inputs) {}
