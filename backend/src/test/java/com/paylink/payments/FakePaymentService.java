package com.paylink.payments;

import com.paylink.integration.BillerOutcome;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link PaymentService}; the
 * owner (Member B) keeps it in sync.
 */
public class FakePaymentService implements PaymentService {

    public record RecordedBillerResult(String paymentRef, BillerOutcome outcome, String reason) {}

    private final Map<String, PaymentView> presets = new ConcurrentHashMap<>();
    private final List<RecordedBillerResult> recordedResults = new CopyOnWriteArrayList<>();

    public void preset(PaymentView view) {
        presets.put(view.reference(), view);
    }

    @Override
    public BillInquiryView inquire(InquiryCommand cmd) {
        throw new UnsupportedOperationException("not faked: consumers C and D do not call it");
    }

    @Override
    public PaymentResult pay(PayCommand cmd, String idempotencyKey) {
        throw new UnsupportedOperationException("not faked: consumers C and D do not call it");
    }

    @Override
    public void onBillerResult(
            String paymentRef, BillerOutcome outcome, String billerReference, String reason) {
        recordedResults.add(new RecordedBillerResult(paymentRef, outcome, reason));
        presets.computeIfPresent(
                paymentRef,
                (ref, existing) -> {
                    if (isFinal(existing.status())) {
                        return existing;
                    }
                    PaymentStatus nextStatus =
                            switch (outcome) {
                                case CONFIRMED -> PaymentStatus.COMPLETED;
                                case REFUSED -> PaymentStatus.REFUNDED;
                                case ACCEPTED_PENDING -> existing.status();
                                case NO_ANSWER -> PaymentStatus.UNKNOWN;
                            };
                    return new PaymentView(
                            existing.id(),
                            existing.reference(),
                            existing.customerId(),
                            existing.agentId(),
                            existing.serviceId(),
                            existing.billerCode(),
                            existing.billAmount(),
                            existing.fee(),
                            existing.total(),
                            nextStatus,
                            existing.createdAt(),
                            Instant.now());
                });
    }

    @Override
    public Optional<PaymentView> findByReference(String paymentRef) {
        return Optional.ofNullable(presets.get(paymentRef));
    }

    @Override
    public List<PaymentView> findCreatedBetween(Instant startInclusive, Instant endExclusive) {
        return presets.values().stream()
                .filter(
                        p ->
                                !p.createdAt().isBefore(startInclusive)
                                        && p.createdAt().isBefore(endExclusive))
                .toList();
    }

    public List<RecordedBillerResult> billerResults() {
        return List.copyOf(recordedResults);
    }

    private static boolean isFinal(PaymentStatus status) {
        return status == PaymentStatus.COMPLETED
                || status == PaymentStatus.REJECTED
                || status == PaymentStatus.REFUNDED;
    }
}
