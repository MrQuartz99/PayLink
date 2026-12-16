package com.paylink.fees.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data JPA repository for {@link PromotionEntity}. */
public interface PromotionJpaRepository extends JpaRepository<PromotionEntity, UUID> {

    List<PromotionEntity> findByBillerIdAndActiveTrueOrderByStartsAtAsc(UUID billerId);

    List<PromotionEntity> findAllByOrderByStartsAtAsc();
}
