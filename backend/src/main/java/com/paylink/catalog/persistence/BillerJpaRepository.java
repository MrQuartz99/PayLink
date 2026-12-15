package com.paylink.catalog.persistence;

import com.paylink.catalog.BillerCategory;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data JPA repository for {@link BillerEntity}. */
public interface BillerJpaRepository extends JpaRepository<BillerEntity, UUID> {

    List<BillerEntity> findByActiveTrueOrderByNameAsc();

    Optional<BillerEntity> findByCode(String code);

    /**
     * Admin biller search (FR-6): {@code query} is a case-insensitive contains on name or code,
     * {@code category}/{@code active} are optional exact filters, sorted by name then id. Callers
     * pass an empty query (never null) to match all, with LIKE wildcards in the query already
     * escaped ({@code !} is the escape character, so a typed {@code %} or {@code _} is literal).
     * The {@code cast(...)} guards the nullable parameters the same way as {@code audit.audit_log}
     * search: PostgreSQL needs a type to infer for a parameter bound as null.
     */
    @Query(
            """
            select b from BillerEntity b
            where (lower(b.name) like lower(concat('%', :query, '%')) escape '!'
                   or lower(b.code) like lower(concat('%', :query, '%')) escape '!')
              and (cast(:category as string) is null or b.category = :category)
              and (cast(:active as boolean) is null or b.active = :active)
            order by b.name asc, b.id asc
            """)
    Page<BillerEntity> searchAdmin(
            @Param("query") String query,
            @Param("category") BillerCategory category,
            @Param("active") Boolean active,
            Pageable pageable);
}
