package com.paylink.fees;

import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link FeeService}; the owner
 * (Member D) keeps it in sync.
 */
public class FakeFeeService implements FeeService {

    private final Money fixedFee;
    private final BigDecimal commissionRate;

    public FakeFeeService() {
        this(Money.of("2.50"), new BigDecimal("0.40"));
    }

    public FakeFeeService(Money fixedFee, BigDecimal commissionRate) {
        this.fixedFee = fixedFee;
        this.commissionRate = commissionRate;
    }

    @Override
    public Money quote(UUID serviceId, Money amount, Instant at) {
        return fixedFee;
    }

    @Override
    public Money commissionFor(Money fee) {
        return fee.multiply(commissionRate);
    }
}
