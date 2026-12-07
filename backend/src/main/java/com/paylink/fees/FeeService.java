package com.paylink.fees;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Public API of the {@code fees} module for quoting service fees and agent commissions. */
public interface FeeService {

    Money quote(UUID serviceId, Money amount, Instant at);

    Money commissionFor(Money fee);
}
