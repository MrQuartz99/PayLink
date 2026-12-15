package com.paylink.catalog.application;

import com.paylink.audit.AdminActionPerformed;
import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.InputFieldInfo;
import com.paylink.catalog.domain.ServiceDefinition;
import com.paylink.catalog.persistence.BillerEntity;
import com.paylink.catalog.persistence.BillerJpaRepository;
import com.paylink.catalog.persistence.BillerServiceEntity;
import com.paylink.catalog.persistence.BillerServiceJpaRepository;
import com.paylink.catalog.persistence.InputFieldEntity;
import com.paylink.catalog.persistence.InputFieldJpaRepository;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import com.paylink.shared.security.CurrentUser;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catalog write side (FR-6, FR-7, plan F9 to F12): create and edit billers and services, enable and
 * disable them. Billers and services are never deleted: disabling sets {@code active = false} so
 * history is kept, and the payments module already rejects new inquiries for disabled entries (422
 * {@code SERVICE_DISABLED} on the flags {@code CatalogService.getService} returns), so this service
 * only has to keep those flags current. Every successful change sets {@code updated_at} (a service
 * change also bumps its biller's) and publishes exactly one {@link AdminActionPerformed}; a PATCH
 * that changes nothing publishes nothing.
 *
 * <p>Codes never change after creation (the integration module keys adapters by biller code), so
 * the update requests carry no code field at all.
 */
@Service
public class CatalogAdminService {

    private static final Pattern CONSTRAINT_NAME =
            Pattern.compile("violates unique constraint\\s+\"([^\"]+)\"");

    private final BillerJpaRepository billerRepository;
    private final BillerServiceJpaRepository serviceRepository;
    private final InputFieldJpaRepository inputFieldRepository;
    private final CatalogProperties catalogProperties;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    @PersistenceContext private EntityManager entityManager;

    public CatalogAdminService(
            BillerJpaRepository billerRepository,
            BillerServiceJpaRepository serviceRepository,
            InputFieldJpaRepository inputFieldRepository,
            CatalogProperties catalogProperties,
            ApplicationEventPublisher publisher,
            Clock clock) {
        this.billerRepository = billerRepository;
        this.serviceRepository = serviceRepository;
        this.inputFieldRepository = inputFieldRepository;
        this.catalogProperties = catalogProperties;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<AdminBillerInfo> listBillers(
            String query, BillerCategory category, Boolean active, int page, int size) {
        String normalizedQuery = query == null ? "" : query.trim();
        // Escape LIKE wildcards so a typed % or _ searches literally ('!' is the escape char).
        String escapedQuery =
                normalizedQuery.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        int clampedSize = Math.min(size, catalogProperties.maxPageSize());
        Page<BillerEntity> billers =
                billerRepository.searchAdmin(
                        escapedQuery, category, active, PageRequest.of(page, clampedSize));
        Map<UUID, Long> counts = new HashMap<>();
        List<UUID> billerIds = billers.getContent().stream().map(BillerEntity::getId).toList();
        if (!billerIds.isEmpty()) {
            for (Object[] row : serviceRepository.countByBillerIds(billerIds)) {
                counts.put((UUID) row[0], (Long) row[1]);
            }
        }
        return billers.map(
                biller ->
                        new AdminBillerInfo(
                                biller.getId(),
                                biller.getCode(),
                                biller.getName(),
                                biller.getCategory(),
                                biller.isActive(),
                                counts.getOrDefault(biller.getId(), 0L)));
    }

    @Transactional(readOnly = true)
    public AdminBillerDetailInfo getBiller(UUID billerId) {
        return detailOf(requireBiller(billerId));
    }

    @Transactional
    public AdminBillerDetailInfo createBiller(
            String code, String name, BillerCategory category, String reason) {
        if (billerRepository.findByCode(code).isPresent()) {
            throw duplicateBillerCode(code);
        }
        Instant now = clock.instant();
        BillerEntity biller =
                new BillerEntity(
                        UUID.randomUUID(),
                        code,
                        requireValidBillerName(name),
                        category,
                        true,
                        now,
                        now);
        try {
            // saveAndFlush inside the try: the unique violation must surface here, not at commit.
            billerRepository.saveAndFlush(biller);
        } catch (DataIntegrityViolationException e) {
            if ("biller_code_key".equals(constraintNameOf(e))) {
                throw duplicateBillerCode(code);
            }
            throw e;
        }
        publishAdmin("BILLER_CREATED", "BILLER", biller.getId(), reason);
        return detailOf(biller);
    }

    @Transactional
    public AdminBillerDetailInfo updateBiller(
            UUID billerId, String name, BillerCategory category, Boolean active, String reason) {
        BillerEntity biller = requireBiller(billerId);
        String newName = name != null ? requireValidBillerName(name) : null;
        boolean nameChanged = newName != null && !newName.equals(biller.getName());
        boolean categoryChanged = category != null && category != biller.getCategory();
        boolean activeChanged = active != null && active != biller.isActive();
        if (!nameChanged && !categoryChanged && !activeChanged) {
            return detailOf(biller); // no-op PATCH: no event, no updated_at bump (plan F9)
        }
        if (nameChanged) {
            biller.setName(newName);
        }
        if (categoryChanged) {
            biller.setCategory(category);
        }
        if (activeChanged) {
            biller.setActive(active);
        }
        biller.setUpdatedAt(clock.instant());
        billerRepository.saveAndFlush(biller);
        // One event per PATCH; enabling/disabling wins over a rename in the same request (F10).
        String action =
                activeChanged
                        ? (biller.isActive() ? "BILLER_ENABLED" : "BILLER_DISABLED")
                        : "BILLER_UPDATED";
        publishAdmin(action, "BILLER", biller.getId(), reason);
        return detailOf(biller);
    }

    @Transactional
    public AdminBillerDetailInfo createService(
            UUID billerId,
            String code,
            String name,
            Money minAmount,
            Money maxAmount,
            List<ServiceDefinition.Field> inputFields,
            String reason) {
        BillerEntity biller = requireBiller(billerId);
        ServiceDefinition definition =
                ServiceDefinition.define(code, name.trim(), minAmount, maxAmount, inputFields);
        if (serviceRepository.findByBillerIdAndCode(billerId, code).isPresent()) {
            throw duplicateServiceCode(code);
        }
        Instant now = clock.instant();
        BillerServiceEntity service =
                new BillerServiceEntity(
                        UUID.randomUUID(),
                        biller,
                        definition.code(),
                        definition.name(),
                        definition.minAmount().amount(),
                        definition.maxAmount().amount(),
                        true,
                        now,
                        now);
        try {
            serviceRepository.saveAndFlush(service);
        } catch (DataIntegrityViolationException e) {
            if ("biller_service_biller_id_code_key".equals(constraintNameOf(e))) {
                throw duplicateServiceCode(code);
            }
            throw e;
        }
        saveInputFields(service, definition.inputFields());
        biller.setUpdatedAt(now);
        publishAdmin("SERVICE_CREATED", "SERVICE", service.getId(), reason);
        return detailOf(requireBiller(billerId));
    }

    @Transactional
    public AdminBillerDetailInfo updateService(
            UUID billerId,
            UUID serviceId,
            String name,
            Money minAmount,
            Money maxAmount,
            List<ServiceDefinition.Field> inputFields,
            Boolean active,
            String reason) {
        BillerServiceEntity service =
                serviceRepository
                        .findById(serviceId)
                        .filter(candidate -> candidate.getBiller().getId().equals(billerId))
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "SERVICE_NOT_FOUND",
                                                "Biller service not found for this biller: "
                                                        + serviceId));
        List<ServiceDefinition.Field> currentFields = toFields(service.getInputFields());
        // Build the stored definition, then apply each sent field through the validated with*
        // methods (plan: a PATCHed bound is compared with the stored other bound); the domain
        // rules are the backstop behind bean validation.
        ServiceDefinition definition =
                ServiceDefinition.define(
                        service.getCode(),
                        service.getName(),
                        Money.of(service.getMinAmount()),
                        Money.of(service.getMaxAmount()),
                        currentFields);
        if (name != null) {
            definition = definition.withName(name.trim());
        }
        if (minAmount != null || maxAmount != null) {
            definition =
                    definition.withAmounts(
                            minAmount != null ? minAmount : definition.minAmount(),
                            maxAmount != null ? maxAmount : definition.maxAmount());
        }
        if (inputFields != null) {
            definition = definition.withInputFields(inputFields);
        }

        boolean nameChanged = !definition.name().equals(service.getName());
        boolean minChanged =
                definition.minAmount().compareTo(Money.of(service.getMinAmount())) != 0;
        boolean maxChanged =
                definition.maxAmount().compareTo(Money.of(service.getMaxAmount())) != 0;
        boolean activeChanged = active != null && active != service.isActive();
        boolean fieldsChanged =
                inputFields != null && !definition.inputFields().equals(currentFields);
        if (!nameChanged && !minChanged && !maxChanged && !activeChanged && !fieldsChanged) {
            return detailOf(requireBiller(billerId)); // no-op PATCH: no event (plan F9)
        }

        Instant now = clock.instant();
        service.setName(definition.name());
        service.setMinAmount(definition.minAmount().amount());
        service.setMaxAmount(definition.maxAmount().amount());
        if (active != null) {
            service.setActive(active);
        }
        service.setUpdatedAt(now);
        if (fieldsChanged) {
            replaceInputFields(service, definition.inputFields());
        } else {
            serviceRepository.saveAndFlush(service);
        }
        service.getBiller().setUpdatedAt(now);
        String action =
                activeChanged
                        ? (service.isActive() ? "SERVICE_ENABLED" : "SERVICE_DISABLED")
                        : "SERVICE_UPDATED";
        publishAdmin(action, "SERVICE", service.getId(), reason);
        return detailOf(requireBiller(billerId));
    }

    private void saveInputFields(
            BillerServiceEntity service, List<ServiceDefinition.Field> fields) {
        List<InputFieldEntity> entities = new ArrayList<>(fields.size());
        for (int i = 0; i < fields.size(); i++) {
            ServiceDefinition.Field field = fields.get(i);
            entities.add(
                    new InputFieldEntity(
                            UUID.randomUUID(),
                            service,
                            field.name(),
                            field.label(),
                            field.pattern(),
                            field.required(),
                            i + 1));
        }
        inputFieldRepository.saveAllAndFlush(entities);
    }

    /**
     * Replaces a service's input fields (plan F9): delete the old rows and flush before inserting
     * the new ones. {@code BillerServiceEntity.inputFields} has no cascade/orphan removal, {@code
     * (service_id, name)} is UNIQUE and Hibernate flushes inserts before deletes, so without the
     * explicit flush re-using a field name would break the constraint.
     */
    private void replaceInputFields(
            BillerServiceEntity service, List<ServiceDefinition.Field> fields) {
        List<InputFieldEntity> old =
                inputFieldRepository.findByServiceIdOrderByPositionAsc(service.getId());
        // Drop the cached inverse-side references first (no cascade is configured, so clearing
        // the collection changes nothing in the database); otherwise flushing the service would
        // try to dirty-check entities that are about to be deleted.
        service.getInputFields().clear();
        inputFieldRepository.deleteAll(old);
        inputFieldRepository.flush();
        serviceRepository.saveAndFlush(service);
        saveInputFields(service, fields);
    }

    /**
     * Builds the detail DTO from fresh database state: flush pending changes and clear the
     * persistence context first, so replaced input-field rows cannot come back stale from the
     * first-level cache.
     */
    private AdminBillerDetailInfo detailOf(BillerEntity biller) {
        UUID billerId = biller.getId();
        entityManager.flush();
        entityManager.clear();
        BillerEntity fresh = requireBiller(billerId);
        List<AdminServiceInfo> services =
                serviceRepository.findAllWithFieldsByBillerIds(List.of(billerId)).stream()
                        .map(this::toServiceInfo)
                        .toList();
        return new AdminBillerDetailInfo(
                fresh.getId(),
                fresh.getCode(),
                fresh.getName(),
                fresh.getCategory(),
                fresh.isActive(),
                fresh.getUpdatedAt(),
                services);
    }

    private AdminServiceInfo toServiceInfo(BillerServiceEntity service) {
        List<InputFieldInfo> fields =
                service.getInputFields().stream()
                        .map(
                                field ->
                                        new InputFieldInfo(
                                                field.getName(),
                                                field.getLabel(),
                                                field.getPattern(),
                                                field.isRequired()))
                        .toList();
        return new AdminServiceInfo(
                service.getId(),
                service.getCode(),
                service.getName(),
                Money.of(service.getMinAmount()),
                Money.of(service.getMaxAmount()),
                service.isActive(),
                fields);
    }

    private List<ServiceDefinition.Field> toFields(List<InputFieldEntity> entities) {
        return entities.stream()
                .map(
                        field ->
                                new ServiceDefinition.Field(
                                        field.getName(),
                                        field.getLabel(),
                                        field.getPattern(),
                                        field.isRequired()))
                .toList();
    }

    /**
     * Trims and validates a biller name (2 to 80 characters after trimming). Bean validation counts
     * the raw string, so without this guard a spaces-only name would be saved as {@code ""} and a
     * one-letter name padded with spaces as a single character. Service names get the same rule
     * from {@code ServiceDefinition}.
     */
    private String requireValidBillerName(String rawName) {
        String trimmed = rawName != null ? rawName.trim() : "";
        if (trimmed.length() < 2 || trimmed.length() > 80) {
            throw new BusinessRuleException(
                    "INVALID_BILLER_NAME", "name must be 2 to 80 characters after trimming");
        }
        return trimmed;
    }

    private BillerEntity requireBiller(UUID billerId) {
        return billerRepository
                .findById(billerId)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "BILLER_NOT_FOUND", "Biller not found: " + billerId));
    }

    private ConflictException duplicateBillerCode(String code) {
        return new ConflictException(
                "DUPLICATE_BILLER_CODE", "Biller code already exists: " + code);
    }

    private ConflictException duplicateServiceCode(String code) {
        return new ConflictException(
                "DUPLICATE_SERVICE_CODE", "Service code already exists for this biller: " + code);
    }

    private String constraintNameOf(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message != null) {
                Matcher matcher = CONSTRAINT_NAME.matcher(message);
                if (matcher.find()) {
                    return matcher.group(1);
                }
            }
        }
        return null;
    }

    private void publishAdmin(String action, String entityType, UUID entityId, String reason) {
        CurrentUser actor = currentUserOrSystem();
        publisher.publishEvent(
                new AdminActionPerformed(
                        actor.username(),
                        actor.role(),
                        action,
                        entityType,
                        entityId.toString(),
                        reason,
                        clock.instant()));
    }

    /** Actor for the audit event (plan F10): the security context, like the accounts services. */
    private CurrentUser currentUserOrSystem() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return new CurrentUser("system", "system", "SYSTEM", null);
        }
        return CurrentUser.from(authentication);
    }
}
