package com.paylink.integration;

import com.paylink.shared.Money;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link BillerGateway}; the
 * owner (Member C) keeps it in sync.
 */
public class FakeBillerGateway implements BillerGateway {

    private final String billerCode;
    private final Queue<BillPaymentResponse> scriptedOutcomes = new ConcurrentLinkedQueue<>();
    private final AtomicReference<Money> nextInquiryAmount =
            new AtomicReference<>(Money.of("350.00"));
    private final AtomicBoolean nextInquiryUnavailable = new AtomicBoolean(false);
    private final List<BillInquiryRequest> inquiryRequests = new CopyOnWriteArrayList<>();
    private final List<BillPaymentRequest> paymentRequests = new CopyOnWriteArrayList<>();

    public FakeBillerGateway(String billerCode) {
        this.billerCode = billerCode;
    }

    public FakeBillerGateway willConfirm() {
        scriptedOutcomes.add(
                new BillPaymentResponse(BillerOutcome.CONFIRMED, "FAKE-REF-OK", null, "Confirmed"));
        return this;
    }

    public FakeBillerGateway willRefuse(String code, String message) {
        scriptedOutcomes.add(new BillPaymentResponse(BillerOutcome.REFUSED, null, code, message));
        return this;
    }

    public FakeBillerGateway willTimeout() {
        scriptedOutcomes.add(
                new BillPaymentResponse(
                        BillerOutcome.NO_ANSWER, null, "TIMEOUT", "Biller timed out"));
        return this;
    }

    public FakeBillerGateway willAcceptPending() {
        scriptedOutcomes.add(
                new BillPaymentResponse(
                        BillerOutcome.ACCEPTED_PENDING, "FAKE-PENDING", null, "Accepted"));
        return this;
    }

    public FakeBillerGateway inquiryAmount(Money amount) {
        nextInquiryAmount.set(amount);
        nextInquiryUnavailable.set(false);
        return this;
    }

    public FakeBillerGateway inquiryUnavailable() {
        nextInquiryUnavailable.set(true);
        return this;
    }

    @Override
    public String billerCode() {
        return billerCode;
    }

    @Override
    public BillInquiryResponse inquire(BillInquiryRequest request) {
        inquiryRequests.add(request);
        if (nextInquiryUnavailable.get()) {
            throw new BillerUnavailableException("Fake biller unavailable: " + billerCode);
        }
        return new BillInquiryResponse(nextInquiryAmount.get(), "Demo Customer", "FAKE-INQ-1");
    }

    @Override
    public BillPaymentResponse pay(BillPaymentRequest request) {
        paymentRequests.add(request);
        return nextOutcome();
    }

    @Override
    public BillPaymentResponse queryStatus(String paymentRef) {
        return nextOutcome();
    }

    public List<BillInquiryRequest> inquiryRequests() {
        return List.copyOf(inquiryRequests);
    }

    public List<BillPaymentRequest> paymentRequests() {
        return List.copyOf(paymentRequests);
    }

    private BillPaymentResponse nextOutcome() {
        BillPaymentResponse next = scriptedOutcomes.poll();
        if (next != null) {
            return next;
        }
        return new BillPaymentResponse(BillerOutcome.CONFIRMED, "FAKE-REF-OK", null, "Confirmed");
    }
}
