package com.paylink.audit.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only repository for {@code audit.audit_log}. Deliberately extends the marker {@link
 * Repository} interface (not {@code JpaRepository}/{@code CrudRepository}) and declares only a
 * search query, so no code path in this module can update or delete an audit row (FR-25,
 * append-only). Inserts go through {@code audit.application.AuditWriter} (a plain JDBC INSERT).
 */
public interface AuditLogRepository extends Repository<AuditLogEntity, UUID> {

    /**
     * Filtered audit search (plan F5): every filter is optional and combined with AND; a null
     * {@code from} means no lower bound and a null {@code toExclusive} means no upper bound (the
     * caller converts the inclusive {@code to} day into an exclusive bound). Newest first. The
     * {@code cast(...)} around each parameter in the {@code is null} check gives PostgreSQL a type
     * to infer for a parameter bound as null; without it the driver fails with "could not determine
     * data type of parameter".
     */
    @Query(
            """
            select a from AuditLogEntity a
            where (cast(:entityType as string) is null or a.entityType = :entityType)
              and (cast(:entityId as string) is null or a.entityId = :entityId)
              and (cast(:actor as string) is null or a.actor = :actor)
              and (cast(:action as string) is null or a.action = :action)
              and (cast(:fromInstant as java.time.Instant) is null
                   or a.occurredAt >= :fromInstant)
              and (cast(:toExclusive as java.time.Instant) is null
                   or a.occurredAt < :toExclusive)
            order by a.occurredAt desc, a.id asc
            """)
    Page<AuditLogEntity> search(
            @Param("entityType") String entityType,
            @Param("entityId") String entityId,
            @Param("actor") String actor,
            @Param("action") String action,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive,
            Pageable pageable);
}
