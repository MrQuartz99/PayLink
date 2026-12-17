package com.paylink.reconciliation.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for {@link ReconciliationReportEntity}. */
public interface ReconciliationReportJpaRepository
        extends JpaRepository<ReconciliationReportEntity, UUID> {

    @EntityGraph(attributePaths = "differences")
    Optional<ReconciliationReportEntity> findWithDifferencesById(UUID id);

    @EntityGraph(attributePaths = "differences")
    @Query(
            """
            SELECT r FROM ReconciliationReportEntity r
            WHERE (:businessDate IS NULL OR r.businessDate = :businessDate)
              AND (:billerCode IS NULL OR r.billerCode = :billerCode)
            ORDER BY r.businessDate DESC, r.createdAt DESC
            """)
    List<ReconciliationReportEntity> findByFilters(
            @Param("businessDate") LocalDate businessDate, @Param("billerCode") String billerCode);
}
