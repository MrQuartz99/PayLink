package com.paylink.fees.application;

import com.paylink.audit.AdminActionPerformed;
import com.paylink.catalog.BillerInfo;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.ServiceInfo;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.FeeTier;
import com.paylink.fees.domain.FeeType;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionRepository;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin use cases for runtime fee and promotion configuration (FR-24). Every change is validated,
 * persisted immediately and published as an audited {@link AdminActionPerformed} event.
 */
@Service
public class FeeAdminService {

    private final FeeRuleRepository feeRuleRepository;
    private final PromotionRepository promotionRepository;
    private final CatalogService catalogService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public FeeAdminService(
            FeeRuleRepository feeRuleRepository,
            PromotionRepository promotionRepository,
            CatalogService catalogService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.feeRuleRepository = feeRuleRepository;
        this.promotionRepository = promotionRepository;
        this.catalogService = catalogService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /** Admin view of a fee rule including the catalog service code for display. */
    public record FeeRuleView(FeeRule rule, String serviceCode) {}

    /** Raw admin input for creating or updating a fee rule. */
    public record FeeRuleCommand(
            UUID serviceId,
            String type,
            String fixedAmount,
            String percentageRate,
            String minFee,
            List<FeeTierCommand> tiers,
            Boolean active,
            String reason) {}

    /** Raw admin input for one tiered fee bracket. */
    public record FeeTierCommand(String upTo, String fee) {}

    /** Raw admin input for creating or updating a promotion window. */
    public record PromotionCommand(
            UUID billerId,
            String name,
            Instant startsAt,
            Instant endsAt,
            Boolean active,
            String reason) {}

    @Transactional(readOnly = true)
    public List<FeeRuleView> listFeeRules() {
        return feeRuleRepository.findAllRules().stream()
                .map(rule -> new FeeRuleView(rule, serviceCodeOrNull(rule.serviceId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Promotion> listPromotions() {
        return promotionRepository.findAllPromotions();
    }

    @Transactional
    public FeeRuleView createFeeRule(FeeRuleCommand command, String actor, String actorRole) {
        Objects.requireNonNull(command, "command must not be null");
        ServiceInfo service = requireService(command.serviceId());
        FeeRule candidate = buildRule(UUID.randomUUID(), command, service.id());
        requireUniqueService(service.id(), null);
        FeeRule saved = feeRuleRepository.save(candidate);
        String reason =
                reasonOr(
                        command.reason(),
                        "Created " + saved.type() + " fee rule for service " + service.code());
        publish(actor, actorRole, "FEE_RULE_CREATED", "FEE_RULE", saved.id(), reason);
        return new FeeRuleView(saved, service.code());
    }

    @Transactional
    public FeeRuleView updateFeeRule(
            UUID id, FeeRuleCommand command, String actor, String actorRole) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(command, "command must not be null");
        FeeRule existing =
                feeRuleRepository
                        .findRuleById(id)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "FEE_RULE_NOT_FOUND", "Fee rule not found: " + id));
        ServiceInfo service = requireService(command.serviceId());
        requireUniqueService(service.id(), existing.id());
        FeeRule candidate = buildRule(existing.id(), command, service.id());
        FeeRule saved = feeRuleRepository.save(candidate);
        String reason =
                reasonOr(
                        command.reason(),
                        "Updated " + saved.type() + " fee rule for service " + service.code());
        publish(actor, actorRole, "FEE_RULE_UPDATED", "FEE_RULE", saved.id(), reason);
        return new FeeRuleView(saved, service.code());
    }

    @Transactional
    public Promotion createPromotion(PromotionCommand command, String actor, String actorRole) {
        Objects.requireNonNull(command, "command must not be null");
        requireActiveBiller(command.billerId());
        Promotion candidate = buildPromotion(UUID.randomUUID(), command);
        Promotion saved = promotionRepository.save(candidate);
        String reason =
                reasonOr(
                        command.reason(),
                        "Created promotion '" + saved.name() + "' for biller " + saved.billerId());
        publish(actor, actorRole, "PROMOTION_CREATED", "PROMOTION", saved.id(), reason);
        return saved;
    }

    @Transactional
    public Promotion updatePromotion(
            UUID id, PromotionCommand command, String actor, String actorRole) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(command, "command must not be null");
        promotionRepository
                .findPromotionById(id)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "PROMOTION_NOT_FOUND", "Promotion not found: " + id));
        requireActiveBiller(command.billerId());
        Promotion candidate = buildPromotion(id, command);
        Promotion saved = promotionRepository.save(candidate);
        String reason =
                reasonOr(
                        command.reason(),
                        "Updated promotion '" + saved.name() + "' for biller " + saved.billerId());
        publish(actor, actorRole, "PROMOTION_UPDATED", "PROMOTION", saved.id(), reason);
        return saved;
    }

    private FeeRule buildRule(UUID id, FeeRuleCommand command, UUID serviceId) {
        FeeType type = parseType(command.type());
        boolean active = command.active() == null || command.active();
        try {
            FeeRule rule =
                    switch (type) {
                        case FIXED -> {
                            Money fixedAmount =
                                    requireMoney(
                                            command.fixedAmount(),
                                            "Fixed amount",
                                            "INVALID_FEE_RULE");
                            yield new FeeRule(
                                    id,
                                    serviceId,
                                    type,
                                    fixedAmount,
                                    null,
                                    null,
                                    active,
                                    List.of());
                        }
                        case PERCENTAGE -> {
                            BigDecimal percentage = parsePercentage(command.percentageRate());
                            Money minimumFee =
                                    requireMoney(
                                            command.minFee(), "Minimum fee", "INVALID_FEE_RULE");
                            yield new FeeRule(
                                    id,
                                    serviceId,
                                    type,
                                    null,
                                    percentage,
                                    minimumFee,
                                    active,
                                    List.of());
                        }
                        case TIERED -> {
                            List<FeeTier> tiers = parseTiers(command.tiers());
                            yield new FeeRule(id, serviceId, type, null, null, null, active, tiers);
                        }
                    };
            // Validates strategy-specific invariants (percentage range, unique tier bounds).
            rule.toStrategy();
            return rule;
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE",
                    ex.getMessage() == null ? "Invalid fee rule configuration" : ex.getMessage());
        }
    }

    private FeeType parseType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            throw new BusinessRuleException("INVALID_FEE_RULE", "Fee type is required");
        }
        try {
            return FeeType.valueOf(rawType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE",
                    "Unsupported fee type: " + rawType + " (expected FIXED, PERCENTAGE, TIERED)");
        }
    }

    private BigDecimal parsePercentage(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE", "Percentage rate is required for a percentage rule");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE", "Percentage rate must be a valid decimal");
        }
        if (value.signum() < 0 || value.compareTo(BigDecimal.ONE) > 0) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE", "Percentage rate must be between 0 and 1");
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private List<FeeTier> parseTiers(List<FeeTierCommand> tierCommands) {
        if (tierCommands == null || tierCommands.isEmpty()) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE", "Tiered rule requires at least one tier");
        }
        return tierCommands.stream().map(this::parseTier).toList();
    }

    private FeeTier parseTier(FeeTierCommand command) {
        if (command == null) {
            throw new BusinessRuleException("INVALID_FEE_RULE", "Fee tier must not be null");
        }
        Money upTo = parseOptionalMoney(command.upTo(), "Tier upper bound", "INVALID_FEE_RULE");
        Money fee = requireMoney(command.fee(), "Tier fee", "INVALID_FEE_RULE");
        try {
            return new FeeTier(upTo, fee);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleException(
                    "INVALID_FEE_RULE",
                    ex.getMessage() == null ? "Invalid fee tier" : ex.getMessage());
        }
    }

    private Promotion buildPromotion(UUID id, PromotionCommand command) {
        Objects.requireNonNull(command.billerId(), "billerId must not be null");
        if (command.startsAt() == null || command.endsAt() == null) {
            throw new BusinessRuleException(
                    "INVALID_PROMOTION", "Promotion start and end times are required");
        }
        if (command.name() == null || command.name().isBlank()) {
            throw new BusinessRuleException("INVALID_PROMOTION", "Promotion name is required");
        }
        String name = command.name().trim();
        if (name.length() > 120) {
            throw new BusinessRuleException(
                    "INVALID_PROMOTION", "Promotion name must be at most 120 characters");
        }
        boolean active = command.active() == null || command.active();
        try {
            return new Promotion(
                    id, command.billerId(), name, command.startsAt(), command.endsAt(), active);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BusinessRuleException(
                    "INVALID_PROMOTION",
                    ex.getMessage() == null ? "Invalid promotion" : ex.getMessage());
        }
    }

    private ServiceInfo requireService(UUID serviceId) {
        if (serviceId == null) {
            throw new BusinessRuleException("INVALID_FEE_RULE", "Service id is required");
        }
        try {
            return catalogService.getService(serviceId);
        } catch (NotFoundException ex) {
            throw new BusinessRuleException("INVALID_FEE_RULE", "Unknown service: " + serviceId);
        }
    }

    private void requireUniqueService(UUID serviceId, UUID currentRuleId) {
        Optional<FeeRule> existing = feeRuleRepository.findRuleByServiceId(serviceId);
        if (existing.isPresent()
                && (currentRuleId == null || !existing.get().id().equals(currentRuleId))) {
            throw new ConflictException(
                    "FEE_RULE_ALREADY_EXISTS",
                    "A fee rule already exists for service " + serviceId);
        }
    }

    private void requireActiveBiller(UUID billerId) {
        if (billerId == null) {
            throw new BusinessRuleException("INVALID_PROMOTION", "Biller id is required");
        }
        List<BillerInfo> billers = catalogService.activeBillers();
        if (billers == null || billers.stream().noneMatch(b -> b.id().equals(billerId))) {
            throw new BusinessRuleException(
                    "INVALID_PROMOTION", "Active biller not found: " + billerId);
        }
    }

    private String serviceCodeOrNull(UUID serviceId) {
        try {
            return catalogService.getService(serviceId).code();
        } catch (NotFoundException ex) {
            return null;
        }
    }

    private Money requireMoney(String raw, String label, String code) {
        Money money = parseOptionalMoney(raw, label, code);
        if (money == null) {
            throw new BusinessRuleException(code, label + " is required");
        }
        return money;
    }

    private Money parseOptionalMoney(String raw, String label, String code) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Money.of(raw);
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException(code, label + " must be a valid decimal amount");
        }
    }

    private void publish(
            String actor,
            String actorRole,
            String action,
            String entityType,
            UUID entityId,
            String reason) {
        Objects.requireNonNull(actor, "actor must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");
        eventPublisher.publishEvent(
                new AdminActionPerformed(
                        actor,
                        actorRole,
                        action,
                        entityType,
                        entityId.toString(),
                        reason,
                        Instant.now(clock)));
    }

    private static String reasonOr(String reason, String fallback) {
        return reason == null || reason.isBlank() ? fallback : reason.trim();
    }
}
