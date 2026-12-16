package com.paylink.fees.persistence;

import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.FeeTier;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionRepository;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence outbound adapter: implements {@link FeeRuleRepository} and {@link
 * PromotionRepository} using Spring Data JPA and maps entities to plain-Java domain models.
 */
@Repository
@Transactional(readOnly = true)
public class JpaFeeRepositoryAdapter implements FeeRuleRepository, PromotionRepository {

    private final FeeRuleJpaRepository feeRuleJpaRepository;
    private final PromotionJpaRepository promotionJpaRepository;
    private final Clock clock;

    public JpaFeeRepositoryAdapter(
            FeeRuleJpaRepository feeRuleJpaRepository,
            PromotionJpaRepository promotionJpaRepository,
            Clock clock) {
        this.feeRuleJpaRepository = feeRuleJpaRepository;
        this.promotionJpaRepository = promotionJpaRepository;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public Optional<FeeRule> findActiveByServiceId(UUID serviceId) {
        return feeRuleJpaRepository
                .findActiveWithTiersByServiceId(serviceId)
                .map(this::toDomainRule);
    }

    @Override
    public List<FeeRule> findAllRules() {
        return feeRuleJpaRepository.findAllWithTiers().stream().map(this::toDomainRule).toList();
    }

    @Override
    public Optional<FeeRule> findRuleById(UUID id) {
        return feeRuleJpaRepository.findByIdWithTiers(id).map(this::toDomainRule);
    }

    @Override
    public Optional<FeeRule> findRuleByServiceId(UUID serviceId) {
        return feeRuleJpaRepository.findByServiceIdWithTiers(serviceId).map(this::toDomainRule);
    }

    @Override
    @Transactional
    public FeeRule save(FeeRule rule) {
        Instant now = Instant.now(clock);
        BigDecimal fixedAmount = toAmountOrNull(rule.fixedAmount());
        BigDecimal percentage = rule.percentage();
        BigDecimal minimumFee = toAmountOrNull(rule.minimumFee());

        FeeRuleEntity entity =
                feeRuleJpaRepository
                        .findById(rule.id())
                        .map(
                                existing -> {
                                    existing.update(
                                            rule.serviceId(),
                                            rule.type(),
                                            fixedAmount,
                                            percentage,
                                            minimumFee,
                                            rule.active(),
                                            now);
                                    // Flush orphan removals before inserting new tiers so the
                                    // unique (fee_rule_id, up_to) constraint cannot collide.
                                    existing.clearTiers();
                                    feeRuleJpaRepository.flush();
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new FeeRuleEntity(
                                                rule.id(),
                                                rule.serviceId(),
                                                rule.type(),
                                                fixedAmount,
                                                percentage,
                                                minimumFee,
                                                rule.active(),
                                                now,
                                                now));

        for (FeeTier tier : rule.tiers()) {
            entity.addTier(
                    new FeeTierEntity(
                            UUID.randomUUID(),
                            toAmountOrNull(tier.upTo()),
                            tier.fee().amount(),
                            now));
        }
        return toDomainRule(feeRuleJpaRepository.saveAndFlush(entity));
    }

    @Override
    public List<Promotion> findActiveByBillerId(UUID billerId) {
        return promotionJpaRepository
                .findByBillerIdAndActiveTrueOrderByStartsAtAsc(billerId)
                .stream()
                .map(this::toDomainPromotion)
                .toList();
    }

    @Override
    public List<Promotion> findAllPromotions() {
        return promotionJpaRepository.findAllByOrderByStartsAtAsc().stream()
                .map(this::toDomainPromotion)
                .toList();
    }

    @Override
    public Optional<Promotion> findPromotionById(UUID id) {
        return promotionJpaRepository.findById(id).map(this::toDomainPromotion);
    }

    @Override
    @Transactional
    public Promotion save(Promotion promotion) {
        Instant now = Instant.now(clock);
        PromotionEntity entity =
                promotionJpaRepository
                        .findById(promotion.id())
                        .map(
                                existing -> {
                                    existing.update(
                                            promotion.billerId(),
                                            promotion.name(),
                                            promotion.startsAt(),
                                            promotion.endsAt(),
                                            promotion.active());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new PromotionEntity(
                                                promotion.id(),
                                                promotion.billerId(),
                                                promotion.name(),
                                                promotion.startsAt(),
                                                promotion.endsAt(),
                                                promotion.active(),
                                                now));
        return toDomainPromotion(promotionJpaRepository.saveAndFlush(entity));
    }

    private FeeRule toDomainRule(FeeRuleEntity entity) {
        List<FeeTier> tiers =
                entity.getTiers().stream()
                        .map(
                                tier ->
                                        new FeeTier(
                                                toMoneyOrNull(tier.getUpTo()),
                                                Money.of(tier.getFee())))
                        .toList();
        return new FeeRule(
                entity.getId(),
                entity.getServiceId(),
                entity.getType(),
                toMoneyOrNull(entity.getFixedAmount()),
                entity.getPercentage(),
                toMoneyOrNull(entity.getMinimumFee()),
                entity.isActive(),
                tiers);
    }

    private Promotion toDomainPromotion(PromotionEntity entity) {
        return new Promotion(
                entity.getId(),
                entity.getBillerId(),
                entity.getName(),
                entity.getStartsAt(),
                entity.getEndsAt(),
                entity.isActive());
    }

    private static Money toMoneyOrNull(BigDecimal value) {
        return value == null ? null : Money.of(value);
    }

    private static BigDecimal toAmountOrNull(Money value) {
        return value == null ? null : value.amount();
    }
}
