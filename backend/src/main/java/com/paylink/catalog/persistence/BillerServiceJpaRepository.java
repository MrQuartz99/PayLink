package com.paylink.catalog.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data JPA repository for {@link BillerServiceEntity}. */
public interface BillerServiceJpaRepository extends JpaRepository<BillerServiceEntity, UUID> {

    @Query(
            """
            select distinct s
            from BillerServiceEntity s
            join fetch s.biller b
            left join fetch s.inputFields f
            where b.id in :billerIds
            order by s.code asc
            """)
    List<BillerServiceEntity> findAllWithFieldsByBillerIds(
            @Param("billerIds") Collection<UUID> billerIds);

    @Query(
            """
            select s
            from BillerServiceEntity s
            join fetch s.biller b
            left join fetch s.inputFields f
            where s.id = :serviceId
            """)
    Optional<BillerServiceEntity> findWithFieldsById(@Param("serviceId") UUID serviceId);
}
