package com.paylink.payments.domain;

import java.util.Optional;
import java.util.UUID;

/** Domain repository port for persisting and loading {@link BillInquiry} records. */
public interface BillInquiryRepository {

    void save(BillInquiry inquiry);

    Optional<BillInquiry> findById(UUID id);
}
