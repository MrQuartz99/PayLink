package com.paylink.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MoneyTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void roundsHalfUpToTwoDecimalPlaces() {
        assertThat(Money.of("0.005")).isEqualTo(Money.of("0.01"));
        assertThat(Money.of("0.004")).isEqualTo(Money.of("0.00"));
        assertThat(Money.of(new BigDecimal("352.505"))).isEqualTo(Money.of("352.51"));
    }

    @Test
    void supportsArithmeticAndComparisons() {
        Money bill = Money.of("350.00");
        Money fee = Money.of("2.50");

        assertThat(bill.add(fee)).isEqualTo(Money.of("352.50"));
        assertThat(bill.subtract(fee)).isEqualTo(Money.of("347.50"));
        assertThat(Money.of("100.00").multiply(new BigDecimal("0.015")))
                .isEqualTo(Money.of("1.50"));
        assertThat(Money.of("50.00").multiply(new BigDecimal("0.015"))).isEqualTo(Money.of("0.75"));
        assertThat(Money.zero().isZero()).isTrue();
        assertThat(Money.of("-1.00").isNegative()).isTrue();
        assertThat(bill.isGreaterThan(fee)).isTrue();
        assertThat(fee.isLessThan(bill)).isTrue();
        assertThat(Money.max(bill, fee)).isEqualTo(bill);
        assertThat(Money.min(bill, fee)).isEqualTo(fee);
    }

    @Test
    void treatsDifferentScalesAsEqual() {
        Money a = Money.of(new BigDecimal("350.0"));
        Money b = Money.of("350.00");
        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
    }

    @Test
    void serialisesAsStringAndDeserialisesFromStringOrNumber() throws Exception {
        Money money = Money.of("352.50");
        String json = jsonMapper.writeValueAsString(money);
        assertThat(json).isEqualTo("\"352.50\"");

        assertThat(jsonMapper.readValue("\"352.50\"", Money.class)).isEqualTo(money);
        assertThat(jsonMapper.readValue("352.5", Money.class)).isEqualTo(money);
    }

    @Test
    void rejectsNullAmountAndUnsupportedCurrency() {
        assertThatThrownBy(() -> new Money(null, "EGP")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Money(BigDecimal.TEN, "USD"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("USD");
    }
}
