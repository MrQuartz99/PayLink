package com.paylink.integration;

/** Port implemented by each biller-specific adapter inside {@code integration.<biller>}. */
public interface BillerGateway {

    String billerCode();

    BillInquiryResponse inquire(BillInquiryRequest request);

    BillPaymentResponse pay(BillPaymentRequest request);

    BillPaymentResponse queryStatus(String paymentRef);
}
