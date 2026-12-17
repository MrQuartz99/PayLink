package com.paylink.fraud.persistence;

import com.paylink.fraud.domain.FraudSettingRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Persistence outbound adapter implementing {@link FraudSettingRepository} via Spring Data JPA. */
@Repository
@Transactional(readOnly = true)
public class JpaFraudSettingRepositoryAdapter implements FraudSettingRepository {

    private final FraudSettingJpaRepository jpaRepository;

    public JpaFraudSettingRepositoryAdapter(FraudSettingJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Map<String, String> findAllSettings() {
        return jpaRepository.findAll().stream()
                .collect(
                        Collectors.toUnmodifiableMap(
                                FraudSettingEntity::getKey, FraudSettingEntity::getValue));
    }

    @Override
    @Transactional
    public void saveSettings(Map<String, String> settings, Instant updatedAt) {
        List<FraudSettingEntity> toSave = new ArrayList<>();
        for (Map.Entry<String, String> entry : settings.entrySet()) {
            FraudSettingEntity entity =
                    jpaRepository
                            .findById(entry.getKey())
                            .orElseGet(
                                    () ->
                                            new FraudSettingEntity(
                                                    entry.getKey(), entry.getValue(), updatedAt));
            entity.updateValue(entry.getValue(), updatedAt);
            toSave.add(entity);
        }
        jpaRepository.saveAll(toSave);
        jpaRepository.flush();
    }
}
