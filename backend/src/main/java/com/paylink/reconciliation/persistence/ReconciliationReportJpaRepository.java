package com.paylink.reconciliation.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link ReconciliationReportEntity}. */
public interface ReconciliationReportJpaRepository
        extends JpaRepository<ReconciliationReportEntity, UUID> {

    @EntityGraph(attributePaths = "differences")
    Optional<ReconciliationReportEntity> findWithDifferencesById(UUID id);

    @EntityGraph(attributePaths = "differences")
    List<ReconciliationReportEntity>
            findByBusinessDateAndBillerCodeOrderByBusinessDateDescCreatedAtDesc(
                    LocalDate businessDate, String billerCode);

    @EntityGraph(attributePaths = "differences")
    List<ReconciliationReportEntity> findByBusinessDateOrderByBusinessDateDescCreatedAtDesc(
            LocalDate businessDate);

    @EntityGraph(attributePaths = "differences")
    List<ReconciliationReportEntity> findByBillerCodeOrderByBusinessDateDescCreatedAtDesc(
            String billerCode);

    @EntityGraph(attributePaths = "differences")
    List<ReconciliationReportEntity> findAllByOrderByBusinessDateDescCreatedAtDesc();

    boolean existsByBillerCodeAndBusinessDateAndFileName(
            String billerCode, LocalDate businessDate, String fileName);
}
