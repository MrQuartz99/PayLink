package com.paylink.fraud.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data JPA repository for {@link FraudSettingEntity}. */
public interface FraudSettingJpaRepository extends JpaRepository<FraudSettingEntity, String> {}
