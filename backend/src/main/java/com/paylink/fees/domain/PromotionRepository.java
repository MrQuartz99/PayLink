package com.paylink.fees.domain;

import java.util.List;
import java.util.UUID;

/** Domain outbound port (plain Java) for loading active biller {@link Promotion} windows. */
public interface PromotionRepository {

    List<Promotion> findActiveByBillerId(UUID billerId);
}
