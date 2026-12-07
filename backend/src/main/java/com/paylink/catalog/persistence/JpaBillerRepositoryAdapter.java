package com.paylink.catalog.persistence;

import com.paylink.catalog.domain.Biller;
import com.paylink.catalog.domain.BillerRepository;
import com.paylink.catalog.domain.BillerService;
import com.paylink.catalog.domain.InputField;
import com.paylink.shared.Money;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/**
 * Persistence outbound adapter: implements {@link BillerRepository} using Spring Data JPA and maps
 * JPA entities to plain-Java domain models.
 */
@Repository
public class JpaBillerRepositoryAdapter implements BillerRepository {

    private final BillerJpaRepository billerJpaRepository;
    private final BillerServiceJpaRepository serviceJpaRepository;

    public JpaBillerRepositoryAdapter(
            BillerJpaRepository billerJpaRepository,
            BillerServiceJpaRepository serviceJpaRepository) {
        this.billerJpaRepository = billerJpaRepository;
        this.serviceJpaRepository = serviceJpaRepository;
    }

    @Override
    public List<Biller> findAllActive() {
        List<BillerEntity> billers = billerJpaRepository.findByActiveTrueOrderByNameAsc();
        if (billers.isEmpty()) {
            return List.of();
        }
        List<UUID> billerIds = billers.stream().map(BillerEntity::getId).toList();
        Map<UUID, List<BillerService>> servicesByBiller =
                serviceJpaRepository.findAllWithFieldsByBillerIds(billerIds).stream()
                        .map(this::toDomainService)
                        .collect(Collectors.groupingBy(BillerService::billerId));

        return billers.stream()
                .map(
                        entity ->
                                new Biller(
                                        entity.getId(),
                                        entity.getCode(),
                                        entity.getName(),
                                        entity.getCategory(),
                                        entity.isActive(),
                                        servicesByBiller.getOrDefault(entity.getId(), List.of())))
                .toList();
    }

    @Override
    public Optional<ServiceWithBiller> findServiceById(UUID serviceId) {
        return serviceJpaRepository
                .findWithFieldsById(serviceId)
                .map(
                        entity ->
                                new ServiceWithBiller(
                                        toDomainService(entity), entity.getBiller().isActive()));
    }

    private BillerService toDomainService(BillerServiceEntity entity) {
        List<InputField> fields =
                entity.getInputFields().stream()
                        .map(
                                f ->
                                        new InputField(
                                                f.getName(),
                                                f.getLabel(),
                                                f.getPattern(),
                                                f.isRequired(),
                                                f.getPosition()))
                        .toList();
        return new BillerService(
                entity.getId(),
                entity.getBiller().getId(),
                entity.getBiller().getCode(),
                entity.getCode(),
                entity.getName(),
                Money.of(entity.getMinAmount()),
                Money.of(entity.getMaxAmount()),
                entity.isActive(),
                fields);
    }
}
