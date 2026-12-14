package com.paylink.payments.domain;

import java.util.Optional;

/** Domain repository port for FR-10 {@link IdempotencyRecord} persistence. */
public interface IdempotencyRepository {

    Optional<IdempotencyRecord> findByKey(String idempotencyKey);

    void save(IdempotencyRecord record);
}
