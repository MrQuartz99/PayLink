package com.paylink.fees.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain outbound port (plain Java) for loading and storing biller {@link Promotion} windows. */
public interface PromotionRepository {

    List<Promotion> findActiveByBillerId(UUID billerId);

    List<Promotion> findAllPromotions();

    Optional<Promotion> findPromotionById(UUID id);

    Promotion save(Promotion promotion);
}
