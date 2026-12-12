package com.paylink.fees;

import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeStrategy;
import com.paylink.fees.domain.FeeTier;
import com.paylink.fees.domain.FeeType;
import com.paylink.fees.domain.FixedFeeStrategy;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionFeeStrategy;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory fake: mirrors the real behaviour of {@link FeeService} using the seeded
 * rules and promotions from V64 (and falling back to {@code defaultFixedFee} for unconfigured
 * services); the owner (Member D) keeps it in sync.
 */
public class FakeFeeService implements FeeService {

    public static final UUID ELECTROCO_BILLER_ID =
            UUID.fromString("11111111-0000-4000-8000-000000000001");
    public static final UUID AQUACO_BILLER_ID =
            UUID.fromString("11111111-0000-4000-8000-000000000002");
    public static final UUID TOPUPNET_BILLER_ID =
            UUID.fromString("11111111-0000-4000-8000-000000000003");
    public static final UUID NETCO_BILLER_ID =
            UUID.fromString("11111111-0000-4000-8000-000000000004");

    public static final UUID ELECTRICITY_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");
    public static final UUID WATER_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    public static final UUID MOBILE_TOPUP_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");
    public static final UUID INTERNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000004");

    private final Money defaultFixedFee;
    private final BigDecimal commissionRate;
    private final Map<UUID, FeeRule> rulesByServiceId = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> billersByServiceId = new ConcurrentHashMap<>();
    private final List<Promotion> promotions;

    public FakeFeeService() {
        this(Money.of("2.50"), new BigDecimal("0.40"));
    }

    public FakeFeeService(Money defaultFixedFee, BigDecimal commissionRate) {
        this.defaultFixedFee =
                Objects.requireNonNull(defaultFixedFee, "defaultFixedFee must not be null");
        this.commissionRate =
                Objects.requireNonNull(commissionRate, "commissionRate must not be null");

        billersByServiceId.put(ELECTRICITY_SERVICE_ID, ELECTROCO_BILLER_ID);
        billersByServiceId.put(WATER_SERVICE_ID, AQUACO_BILLER_ID);
        billersByServiceId.put(MOBILE_TOPUP_SERVICE_ID, TOPUPNET_BILLER_ID);
        billersByServiceId.put(INTERNET_SERVICE_ID, NETCO_BILLER_ID);

        rulesByServiceId.put(
                ELECTRICITY_SERVICE_ID,
                new FeeRule(
                        UUID.fromString("77777777-0000-4000-8000-000000000001"),
                        ELECTRICITY_SERVICE_ID,
                        FeeType.FIXED,
                        Money.of("2.50"),
                        null,
                        null,
                        true,
                        List.of()));
        rulesByServiceId.put(
                WATER_SERVICE_ID,
                new FeeRule(
                        UUID.fromString("77777777-0000-4000-8000-000000000002"),
                        WATER_SERVICE_ID,
                        FeeType.FIXED,
                        Money.of("2.50"),
                        null,
                        null,
                        true,
                        List.of()));
        rulesByServiceId.put(
                MOBILE_TOPUP_SERVICE_ID,
                new FeeRule(
                        UUID.fromString("77777777-0000-4000-8000-000000000003"),
                        MOBILE_TOPUP_SERVICE_ID,
                        FeeType.PERCENTAGE,
                        null,
                        new BigDecimal("0.0150"),
                        Money.of("1.00"),
                        true,
                        List.of()));
        rulesByServiceId.put(
                INTERNET_SERVICE_ID,
                new FeeRule(
                        UUID.fromString("77777777-0000-4000-8000-000000000004"),
                        INTERNET_SERVICE_ID,
                        FeeType.TIERED,
                        null,
                        null,
                        null,
                        true,
                        List.of(
                                new FeeTier(Money.of("200.00"), Money.of("2.00")),
                                new FeeTier(null, Money.of("4.00")))));

        this.promotions =
                List.of(
                        new Promotion(
                                UUID.fromString("88888888-0000-4000-8000-000000000001"),
                                ELECTROCO_BILLER_ID,
                                "New Year Electricity Zero Fee Promo",
                                Instant.parse("2026-01-01T00:00:00Z"),
                                Instant.parse("2026-01-31T23:59:59Z"),
                                true));
    }

    @Override
    public Money quote(UUID serviceId, Money amount, Instant at) {
        Objects.requireNonNull(serviceId, "serviceId must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(at, "at must not be null");

        FeeRule rule = rulesByServiceId.get(serviceId);
        FeeStrategy strategy =
                rule != null && rule.active()
                        ? rule.toStrategy()
                        : new FixedFeeStrategy(defaultFixedFee);

        UUID billerId = billersByServiceId.get(serviceId);
        if (billerId != null) {
            for (Promotion promotion : promotions) {
                if (promotion.billerId().equals(billerId) && promotion.isActive(at)) {
                    strategy = new PromotionFeeStrategy(promotion, strategy, at);
                    break;
                }
            }
        }
        return strategy.calculate(amount);
    }

    @Override
    public Money commissionFor(Money fee) {
        Objects.requireNonNull(fee, "fee must not be null");
        if (fee.isNegative()) {
            throw new IllegalArgumentException("Fee must not be negative");
        }
        return fee.multiply(commissionRate);
    }
}
