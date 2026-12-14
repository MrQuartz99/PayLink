package com.paylink.payments.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link BillInquiryEntity}. */
public interface BillInquiryJpaRepository extends JpaRepository<BillInquiryEntity, UUID> {}
