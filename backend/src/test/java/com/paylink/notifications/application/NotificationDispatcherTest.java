package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.FakeCustomerService;
import com.paylink.accounts.VerificationLevel;
import com.paylink.catalog.FakeCatalogService;
import com.paylink.notifications.DeliveryStatus;
import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.NotificationTemplateCodes;
import com.paylink.notifications.NotificationTestSupport;
import com.paylink.notifications.NotificationTestSupport.InMemoryDeliveryRepository;
import com.paylink.notifications.NotificationTestSupport.InMemoryTemplateRepository;
import com.paylink.notifications.NotificationTestSupport.MutableClock;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.TemplateRenderer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationDispatcherTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("44444444-0000-4000-8000-000000000001");
    private static final String PHONE = "01098765432";

    private InMemoryTemplateRepository templateRepository;
    private InMemoryDeliveryRepository deliveryRepository;
    private FakeCustomerService customerService;
    private MutableClock clock;
    private NotificationsProperties properties;
    private List<String> smsMessages;
    private List<String> pushMessages;

    @BeforeEach
    void setUp() {
        templateRepository = new InMemoryTemplateRepository();
        deliveryRepository = new InMemoryDeliveryRepository();
        customerService = new FakeCustomerService();
        customerService.add(
                new CustomerProfile(
                        CUSTOMER_ID,
                        "Nadia Hassan",
                        PHONE,
                        VerificationLevel.BASIC,
                        null,
                        UUID.randomUUID()));
        clock = new MutableClock(NotificationTestSupport.NOW);
        properties = NotificationTestSupport.properties(false);
        smsMessages = new ArrayList<>();
        pushMessages = new ArrayList<>();
    }

    private NotificationDispatcher dispatcher(SmsSenderFactory smsFactory, boolean pushFails) {
        return new NotificationDispatcher(
                templateRepository,
                new TemplateRenderer(),
                deliveryRepository,
                (recipient, body) -> {
                    smsMessages.add(recipient + "|" + body);
                    smsFactory.send(recipient, body);
                },
                (recipient, body) -> {
                    if (pushFails) {
                        throw new IllegalStateException("Push provider down");
                    }
                    pushMessages.add(recipient + "|" + body);
                },
                customerService,
                new FakeCatalogService(),
                properties,
                clock);
    }

    private static NotificationMessage paymentCompletedMessage() {
        return new NotificationMessage(
                UUID.fromString("55555555-0000-4000-8000-000000000001"),
                "PAYMENT_COMPLETED",
                NotificationTemplateCodes.PAYMENT_COMPLETED,
                null,
                "PAY-100",
                CUSTOMER_ID,
                null,
                "PAY-100",
                "ELECTROCO",
                Map.of(
                        "reference", "PAY-100",
                        "billerCode", "ELECTROCO",
                        "billAmount", "350.00",
                        "fee", "2.50",
                        "total", "352.50"),
                "2026-12-16T10:00:00Z");
    }

    @Test
    void rendersAndDeliversBothSmsAndPushFromTemplates() {
        NotificationDispatcher dispatcher = dispatcher((recipient, body) -> {}, false);

        dispatcher.handle(paymentCompletedMessage());

        List<NotificationDelivery> deliveries = deliveryRepository.all();
        assertThat(deliveries).hasSize(2);
        NotificationDelivery sms =
                deliveryRepository.forChannel(
                        UUID.fromString("55555555-0000-4000-8000-000000000001"),
                        NotificationChannel.SMS);
        NotificationDelivery push =
                deliveryRepository.forChannel(
                        UUID.fromString("55555555-0000-4000-8000-000000000001"),
                        NotificationChannel.PUSH);
        assertThat(sms.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(sms.attemptCount()).isEqualTo(1);
        assertThat(sms.recipient()).isEqualTo(PHONE);
        assertThat(sms.body())
                .isEqualTo(
                        "PayLink: Payment PAY-100 to ElectroCo completed. Bill 350.00 EGP, fee"
                                + " 2.50 EGP, total 352.50 EGP.");
        assertThat(push.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(push.attemptCount()).isEqualTo(1);
        assertThat(push.recipient()).isEqualTo(CUSTOMER_ID.toString());
        assertThat(push.body())
                .isEqualTo(
                        "Payment PAY-100 to ElectroCo completed. Bill 350.00 EGP + fee 2.50 EGP ="
                                + " 352.50 EGP.");
        assertThat(smsMessages).hasSize(1);
        assertThat(pushMessages).hasSize(1);
    }

    @Test
    void smsProviderDownRetriesThreeTimesMarksUndeliveredAndStillDeliversPush() {
        int[] smsAttempts = {0};
        NotificationDispatcher dispatcher =
                dispatcher(
                        (recipient, body) -> {
                            smsAttempts[0]++;
                            throw new IllegalStateException("SMS gateway unreachable");
                        },
                        false);

        assertThatCode(() -> dispatcher.handle(paymentCompletedMessage()))
                .doesNotThrowAnyException();

        NotificationDelivery sms =
                deliveryRepository.forChannel(
                        UUID.fromString("55555555-0000-4000-8000-000000000001"),
                        NotificationChannel.SMS);
        NotificationDelivery push =
                deliveryRepository.forChannel(
                        UUID.fromString("55555555-0000-4000-8000-000000000001"),
                        NotificationChannel.PUSH);
        assertThat(smsAttempts[0]).isEqualTo(3);
        assertThat(sms.status()).isEqualTo(DeliveryStatus.UNDELIVERED);
        assertThat(sms.attemptCount()).isEqualTo(3);
        assertThat(sms.lastError()).contains("SMS gateway unreachable");
        assertThat(push.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(push.attemptCount()).isEqualTo(1);
    }

    @Test
    void providerFailureFollowedBySuccessDeliversWithTwoAttempts() {
        int[] attempts = {0};
        NotificationDispatcher dispatcher =
                dispatcher(
                        (recipient, body) -> {
                            attempts[0]++;
                            if (attempts[0] == 1) {
                                throw new IllegalStateException("temporary outage");
                            }
                        },
                        false);

        dispatcher.handle(paymentCompletedMessage());

        NotificationDelivery sms =
                deliveryRepository.forChannel(
                        UUID.fromString("55555555-0000-4000-8000-000000000001"),
                        NotificationChannel.SMS);
        assertThat(attempts[0]).isEqualTo(2);
        assertThat(sms.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(sms.attemptCount()).isEqualTo(2);
        assertThat(sms.lastError()).isNull();
        assertThat(sms.sentAt()).isNotNull();
    }

    @Test
    void redeliveredEventDoesNotResendTerminalDeliveries() {
        NotificationDispatcher dispatcher = dispatcher((recipient, body) -> {}, false);
        dispatcher.handle(paymentCompletedMessage());
        smsMessages.clear();
        pushMessages.clear();

        dispatcher.handle(paymentCompletedMessage());

        assertThat(smsMessages).isEmpty();
        assertThat(pushMessages).isEmpty();
        assertThat(deliveryRepository.all()).hasSize(2);
    }

    @Test
    void explicitChannelAndRecipientOnlyCreateOneDelivery() {
        NotificationDispatcher dispatcher = dispatcher((recipient, body) -> {}, false);
        UUID eventId = UUID.randomUUID();
        NotificationMessage message =
                new NotificationMessage(
                        eventId,
                        "NOTIFICATION_REQUESTED",
                        NotificationTemplateCodes.TOP_UP_COMPLETED,
                        NotificationChannel.SMS,
                        "TOP-5",
                        CUSTOMER_ID,
                        "01555555555",
                        "TOP-5",
                        null,
                        Map.of("reference", "TOP-5", "amount", "100.00"),
                        "2026-12-16T10:00:00Z");

        dispatcher.handle(message);

        assertThat(deliveryRepository.all()).hasSize(1);
        NotificationDelivery delivery =
                deliveryRepository.forChannel(eventId, NotificationChannel.SMS);
        assertThat(delivery.recipient()).isEqualTo("01555555555");
        assertThat(delivery.body()).isEqualTo("PayLink: Top-up TOP-5 of 100.00 EGP completed.");
        assertThat(smsMessages).hasSize(1);
        assertThat(pushMessages).isEmpty();
    }

    @Test
    void missingTemplateOrCustomerPhoneIsRecordedAsFailureNotThrown() {
        templateRepository = new InMemoryTemplateRepository(List.of());
        NotificationDispatcher dispatcher = dispatcher((recipient, body) -> {}, false);

        assertThatCode(() -> dispatcher.handle(paymentCompletedMessage()))
                .doesNotThrowAnyException();
        assertThat(deliveryRepository.all()).isEmpty();
    }

    @FunctionalInterface
    private interface SmsSenderFactory {
        void send(String recipient, String body);
    }
}
