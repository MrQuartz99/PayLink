package com.paylink.integration;

import com.paylink.shared.Money;

/** Response returned by {@link BillerGateway#inquire(BillInquiryRequest)}. */
public record BillInquiryResponse(Money amountDue, String customerName, String billerReference) {}
