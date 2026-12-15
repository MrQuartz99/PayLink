package com.paylink.payments.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain repository port for persisting and querying {@link RetryTask} records (FR-13). */
public interface RetryTaskRepository {

    void save(RetryTask task);

    List<RetryTask> findDuePending(Instant now);

    List<RetryTask> findByPaymentId(UUID paymentId);

    void cancelPendingForPayment(UUID paymentId, Instant now);
}
