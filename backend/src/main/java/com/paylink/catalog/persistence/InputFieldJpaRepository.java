package com.paylink.catalog.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data JPA repository for {@link InputFieldEntity}. */
public interface InputFieldJpaRepository extends JpaRepository<InputFieldEntity, UUID> {

    List<InputFieldEntity> findByServiceIdOrderByPositionAsc(UUID serviceId);
}
