package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.NotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// TODO(Member A): extend CustomerServiceContract
class FakeCustomerServiceTest {

    @Test
    void returnsPreloadedDemoCustomerAndThrowsForUnknown() {
        FakeCustomerService service = new FakeCustomerService();

        CustomerProfile demo = service.profileOf(FakeCustomerService.DEMO_CUSTOMER_ID);
        assertThat(demo.level()).isEqualTo(VerificationLevel.BASIC);
        assertThat(demo.blockedUntil()).isNull();

        assertThatThrownBy(() -> service.profileOf(UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }
}
