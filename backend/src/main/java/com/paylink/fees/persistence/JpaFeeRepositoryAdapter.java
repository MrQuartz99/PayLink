package com.paylink.fees.persistence;

import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.FeeTier;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionRepository;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.util.List;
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

    public JpaFeeRepositoryAdapter(
            FeeRuleJpaRepository feeRuleJpaRepository,
            PromotionJpaRepository promotionJpaRepository) {
        this.feeRuleJpaRepository = feeRuleJpaRepository;
        this.promotionJpaRepository = promotionJpaRepository;
    }

    @Override
    public java.util.Optional<FeeRule> findActiveByServiceId(UUID serviceId) {
        return feeRuleJpaRepository
                .findActiveWithTiersByServiceId(serviceId)
                .map(this::toDomainRule);
    }

    @Override
    public List<Promotion> findActiveByBillerId(UUID billerId) {
        return promotionJpaRepository
                .findByBillerIdAndActiveTrueOrderByStartsAtAsc(billerId)
                .stream()
                .map(this::toDomainPromotion)
                .toList();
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
}
