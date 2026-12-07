package com.paylink.fees;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// TODO(Member D): extend FeeServiceContract
class FakeFeeServiceTest {

    @Test
    void quotesFixedFeeAndCalculatesFortyPercentCommission() {
        FakeFeeService feeService = new FakeFeeService();

        Money fee = feeService.quote(UUID.randomUUID(), Money.of("350.00"), Instant.now());
        assertThat(fee).isEqualTo(Money.of("2.50"));
        assertThat(feeService.commissionFor(fee)).isEqualTo(Money.of("1.00"));
    }
}
