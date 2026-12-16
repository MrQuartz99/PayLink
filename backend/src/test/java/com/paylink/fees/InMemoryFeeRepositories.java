package com.paylink.fees;

import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory domain repository fakes for fees admin service and controller tests. */
public final class InMemoryFeeRepositories {

    private InMemoryFeeRepositories() {}

    public static final class Rules implements FeeRuleRepository {

        private final Map<UUID, FeeRule> byId = new ConcurrentHashMap<>();

        @Override
        public Optional<FeeRule> findActiveByServiceId(UUID serviceId) {
            return byId.values().stream()
                    .filter(rule -> rule.active() && rule.serviceId().equals(serviceId))
                    .findFirst();
        }

        @Override
        public List<FeeRule> findAllRules() {
            return byId.values().stream().sorted(Comparator.comparing(FeeRule::id)).toList();
        }

        @Override
        public Optional<FeeRule> findRuleById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<FeeRule> findRuleByServiceId(UUID serviceId) {
            return byId.values().stream()
                    .filter(rule -> rule.serviceId().equals(serviceId))
                    .findFirst();
        }

        @Override
        public FeeRule save(FeeRule rule) {
            byId.put(rule.id(), rule);
            return rule;
        }

        public void clear() {
            byId.clear();
        }
    }

    public static final class Promotions implements PromotionRepository {

        private final Map<UUID, Promotion> byId = new ConcurrentHashMap<>();

        @Override
        public List<Promotion> findActiveByBillerId(UUID billerId) {
            return byId.values().stream()
                    .filter(
                            promotion ->
                                    promotion.active() && promotion.billerId().equals(billerId))
                    .sorted(Comparator.comparing(Promotion::startsAt))
                    .toList();
        }

        @Override
        public List<Promotion> findAllPromotions() {
            return byId.values().stream()
                    .sorted(Comparator.comparing(Promotion::startsAt))
                    .toList();
        }

        @Override
        public Optional<Promotion> findPromotionById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Promotion save(Promotion promotion) {
            byId.put(promotion.id(), promotion);
            return promotion;
        }

        public void clear() {
            byId.clear();
        }
    }
}
