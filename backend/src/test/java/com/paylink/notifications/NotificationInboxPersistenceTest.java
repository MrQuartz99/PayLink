package com.paylink.notifications;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.TestcontainersConfiguration;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationDeliveryRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;

/**
 * Testcontainers PostgreSQL test for the customer inbox query on {@code notification_delivery}:
 * customer isolation, newest-first ordering and the channel filter (FR-22, FR-23).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NotificationInboxPersistenceTest {

    @Autowired private NotificationDeliveryRepository deliveryRepository;

    @Test
    void inboxIsIsolatedPerCustomerOrderedNewestFirstAndFilterable() {
        UUID customer = UUID.randomUUID();
        UUID otherCustomer = UUID.randomUUID();
        save(customer, NotificationChannel.SMS, "2026-12-01T08:00:00Z", "PAY-1");
        save(customer, NotificationChannel.PUSH, "2026-12-02T08:00:00Z", "PAY-2");
        save(customer, NotificationChannel.SMS, "2026-12-03T08:00:00Z", "PAY-3");
        save(otherCustomer, NotificationChannel.SMS, "2026-12-04T08:00:00Z", "PAY-4");

        Page<NotificationDelivery> all = deliveryRepository.findByCustomer(customer, null, 0, 10);
        assertThat(all.getTotalElements()).isEqualTo(3);
        assertThat(all.getContent())
                .extracting(NotificationDelivery::correlationId)
                .containsExactly("PAY-3", "PAY-2", "PAY-1");

        Page<NotificationDelivery> smsOnly =
                deliveryRepository.findByCustomer(customer, NotificationChannel.SMS, 0, 10);
        assertThat(smsOnly.getContent())
                .extracting(NotificationDelivery::correlationId)
                .containsExactly("PAY-3", "PAY-1");
    }

    private void save(UUID customer, NotificationChannel channel, String at, String ref) {
        deliveryRepository.save(
                NotificationDelivery.pending(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "PAYMENT_COMPLETED",
                        ref,
                        customer,
                        "+201000000000",
                        channel,
                        NotificationTemplateCodes.PAYMENT_COMPLETED,
                        "Payment completed.",
                        Instant.parse(at)));
    }
}
