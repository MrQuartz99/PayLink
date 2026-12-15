package com.paylink.payments.persistence;

import com.paylink.payments.PaymentStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for {@link PaymentEntity}. */
public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, UUID> {

    Optional<PaymentEntity> findByReference(String reference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentEntity p WHERE p.reference = :reference")
    Optional<PaymentEntity> findByReferenceForUpdate(@Param("reference") String reference);

    List<PaymentEntity> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    long countByCustomerId(UUID customerId);

    @Query(
            """
            SELECT COALESCE(SUM(p.billAmount), 0)
            FROM PaymentEntity p
            WHERE p.customerId = :customerId
              AND p.createdAt >= :since
              AND p.status IN :statuses
            """)
    BigDecimal sumBillAmountSince(
            @Param("customerId") UUID customerId,
            @Param("since") Instant since,
            @Param("statuses") Collection<PaymentStatus> statuses);

    @Query(
            """
            SELECT COUNT(p)
            FROM PaymentEntity p
            WHERE p.customerId = :customerId
              AND p.createdAt >= :since
              AND p.status <> :excludedStatus
            """)
    long countRecentExcludingStatus(
            @Param("customerId") UUID customerId,
            @Param("since") Instant since,
            @Param("excludedStatus") PaymentStatus excludedStatus);

    @Query(
            """
            SELECT p
            FROM PaymentEntity p
            WHERE (:reference IS NULL OR LOWER(p.reference) LIKE LOWER(CONCAT('%', :reference, '%')))
              AND (:status IS NULL OR p.status = :status)
              AND (:billerCode IS NULL OR UPPER(p.billerCode) = UPPER(:billerCode))
            ORDER BY p.createdAt DESC
            """)
    List<PaymentEntity> search(
            @Param("reference") String reference,
            @Param("status") PaymentStatus status,
            @Param("billerCode") String billerCode,
            Pageable pageable);

    @Query(
            """
            SELECT COUNT(p)
            FROM PaymentEntity p
            WHERE (:reference IS NULL OR LOWER(p.reference) LIKE LOWER(CONCAT('%', :reference, '%')))
              AND (:status IS NULL OR p.status = :status)
              AND (:billerCode IS NULL OR UPPER(p.billerCode) = UPPER(:billerCode))
            """)
    long countSearch(
            @Param("reference") String reference,
            @Param("status") PaymentStatus status,
            @Param("billerCode") String billerCode);

    @Query(
            """
            SELECT p
            FROM PaymentEntity p
            WHERE p.createdAt >= :startInclusive
              AND p.createdAt < :endExclusive
            ORDER BY p.createdAt ASC
            """)
    List<PaymentEntity> findCreatedBetween(
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);
}
