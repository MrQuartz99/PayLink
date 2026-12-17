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

    Optional<BillerServiceEntity> findByBillerIdAndCode(UUID billerId, String code);

    /** Service counts per biller (all services, active or not) for the admin list rows. */
    @Query(
            """
            select s.biller.id, count(s) from BillerServiceEntity s
            where s.biller.id in :billerIds
            group by s.biller.id
            """)
    List<Object[]> countByBillerIds(@Param("billerIds") Collection<UUID> billerIds);
}
