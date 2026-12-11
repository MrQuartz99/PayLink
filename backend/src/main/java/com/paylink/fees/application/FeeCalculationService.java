package com.paylink.fees.application;

import com.paylink.catalog.CatalogService;
import com.paylink.fees.FeeService;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.FeeStrategy;
import com.paylink.fees.domain.FixedFeeStrategy;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionFeeStrategy;
import com.paylink.fees.domain.PromotionRepository;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application layer implementation of {@link FeeService}. Resolves database-backed fee rules and
 * biller promotions (falling back to {@code paylink.fees.default-fixed-fee} when no active rule is
 * configured) and computes agent commission using {@code paylink.fees.agent-commission-rate}.
 */
@Service
@Primary
@Transactional(readOnly = true)
public class FeeCalculationService implements FeeService {

    private final FeeRuleRepository feeRuleRepository;
    private final PromotionRepository promotionRepository;
    private final CatalogService catalogService;
    private final FeesProperties properties;

    public FeeCalculationService(
            FeeRuleRepository feeRuleRepository,
            PromotionRepository promotionRepository,
            CatalogService catalogService,
            FeesProperties properties) {
        this.feeRuleRepository = feeRuleRepository;
        this.promotionRepository = promotionRepository;
        this.catalogService = catalogService;
        this.properties = properties;
    }

    @Override
    public Money quote(UUID serviceId, Money amount, Instant at) {
        Objects.requireNonNull(serviceId, "serviceId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(at, "at must not be null");

        FeeStrategy baseStrategy =
                feeRuleRepository
                        .findActiveByServiceId(serviceId)
                        .map(FeeRule::toStrategy)
                        .orElseGet(
                                () -> new FixedFeeStrategy(Money.of(properties.defaultFixedFee())));

        FeeStrategy effectiveStrategy = applyPromotions(serviceId, baseStrategy, at);
        return effectiveStrategy.calculate(amount);
    }

    @Override
    public Money commissionFor(Money fee) {
        Objects.requireNonNull(fee, "fee must not be null");
        if (fee.isNegative()) {
            throw new IllegalArgumentException("Fee must not be negative");
        }
        return fee.multiply(properties.agentCommissionRate());
    }

    private FeeStrategy applyPromotions(UUID serviceId, FeeStrategy baseStrategy, Instant at) {
        Optional<UUID> billerId = resolveBillerId(serviceId);
        if (billerId.isEmpty()) {
            return baseStrategy;
        }
        List<Promotion> promotions = promotionRepository.findActiveByBillerId(billerId.get());
        FeeStrategy strategy = baseStrategy;
        for (Promotion promotion : promotions) {
            if (promotion.isActive(at)) {
                return new PromotionFeeStrategy(promotion, strategy, at);
            }
        }
        return strategy;
    }

    private Optional<UUID> resolveBillerId(UUID serviceId) {
        try {
            return Optional.of(catalogService.getService(serviceId).billerId());
        } catch (NotFoundException ex) {
            return Optional.empty();
        }
    }
}
