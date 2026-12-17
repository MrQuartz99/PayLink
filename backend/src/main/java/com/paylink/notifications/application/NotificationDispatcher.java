package com.paylink.notifications.application;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.catalog.CatalogService;
import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.MessageTemplate;
import com.paylink.notifications.domain.MessageTemplateRepository;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationDeliveryRepository;
import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.PushSender;
import com.paylink.notifications.domain.SmsSender;
import com.paylink.notifications.domain.TemplateRenderer;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Renders templates, records delivery attempts and retries each channel up to the configured limit
 * (FR-22, FR-23). Provider failures are persisted as {@code RETRYING} / {@code UNDELIVERED} and
 * never propagate to callers, keeping payment transactions isolated from notification outages.
 */
@Service
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    private static final int MAX_ERROR_LENGTH = 1000;

    private final MessageTemplateRepository templateRepository;
    private final TemplateRenderer templateRenderer;
    private final NotificationDeliveryRepository deliveryRepository;
    private final SmsSender smsSender;
    private final PushSender pushSender;
    private final CustomerService customerService;
    private final CatalogService catalogService;
    private final NotificationsProperties properties;
    private final Clock clock;

    public NotificationDispatcher(
            MessageTemplateRepository templateRepository,
            TemplateRenderer templateRenderer,
            NotificationDeliveryRepository deliveryRepository,
            SmsSender smsSender,
            PushSender pushSender,
            CustomerService customerService,
            CatalogService catalogService,
            NotificationsProperties properties,
            Clock clock) {
        this.templateRepository = templateRepository;
        this.templateRenderer = templateRenderer;
        this.deliveryRepository = deliveryRepository;
        this.smsSender = smsSender;
        this.pushSender = pushSender;
        this.customerService = customerService;
        this.catalogService = catalogService;
        this.properties = properties;
        this.clock = clock;
    }

    public void handle(NotificationMessage message) {
        Objects.requireNonNull(message, "message must not be null");
        List<NotificationChannel> channels =
                message.channel() == null
                        ? List.of(NotificationChannel.SMS, NotificationChannel.PUSH)
                        : List.of(message.channel());
        for (NotificationChannel channel : channels) {
            try {
                deliver(message, channel);
            } catch (RuntimeException ex) {
                log.error(
                        "Notification event {} (template={}) could not be prepared for channel {}",
                        message.eventId(),
                        message.templateCode(),
                        channel,
                        ex);
            }
        }
    }

    private void deliver(NotificationMessage message, NotificationChannel channel) {
        Optional<NotificationDelivery> existing =
                deliveryRepository.findByEventIdAndChannel(message.eventId(), channel);
        NotificationDelivery delivery;
        if (existing.isPresent()) {
            delivery = existing.get();
            if (!delivery.canAttempt(properties.maxAttempts())) {
                return;
            }
        } else {
            PreparedNotification prepared = prepare(message, channel);
            Instant now = clock.instant();
            delivery =
                    NotificationDelivery.pending(
                            UUID.randomUUID(),
                            message.eventId(),
                            message.eventType(),
                            message.correlationId(),
                            message.customerId(),
                            prepared.recipient(),
                            channel,
                            message.templateCode(),
                            prepared.body(),
                            now);
            deliveryRepository.save(delivery);
        }
        attemptDelivery(delivery);
    }

    private PreparedNotification prepare(NotificationMessage message, NotificationChannel channel) {
        MessageTemplate template =
                templateRepository
                        .findActive(message.templateCode(), channel)
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "No active notification template "
                                                        + message.templateCode()
                                                        + " for channel "
                                                        + channel));
        Map<String, String> variables = new LinkedHashMap<>(message.variables());
        CustomerProfile customer = customerService.profileOf(message.customerId());
        variables.putIfAbsent("customerName", customer.fullName());

        String billerCode = message.billerCode();
        if (billerCode != null && !billerCode.isBlank() && !variables.containsKey("billerName")) {
            variables.put("billerName", resolveBillerName(billerCode));
        }

        String recipient =
                message.recipient() == null || message.recipient().isBlank()
                        ? resolveRecipient(customer, channel)
                        : message.recipient();
        String body = templateRenderer.render(template.bodyTemplate(), variables);
        return new PreparedNotification(recipient, body);
    }

    private String resolveBillerName(String billerCode) {
        return catalogService.activeBillers().stream()
                .filter(biller -> biller.code().equalsIgnoreCase(billerCode))
                .map(biller -> biller.name())
                .findFirst()
                .orElse(billerCode);
    }

    private static String resolveRecipient(CustomerProfile customer, NotificationChannel channel) {
        if (channel == NotificationChannel.SMS) {
            if (customer.phone() == null || customer.phone().isBlank()) {
                throw new IllegalStateException(
                        "Customer " + customer.id() + " has no phone number for SMS");
            }
            return customer.phone();
        }
        return customer.id().toString();
    }

    private void attemptDelivery(NotificationDelivery delivery) {
        int maxAttempts = properties.maxAttempts();
        while (delivery.canAttempt(maxAttempts)) {
            Instant attemptTime = clock.instant();
            try {
                send(delivery);
            } catch (RuntimeException ex) {
                String error = describe(ex);
                delivery.recordAttemptFailure(error, maxAttempts, attemptTime);
                deliveryRepository.save(delivery);
                log.warn(
                        "Notification {} channel {} attempt {}/{} failed: {}",
                        delivery.eventId(),
                        delivery.channel(),
                        delivery.attemptCount(),
                        maxAttempts,
                        error);
                continue;
            }
            delivery.recordSuccess(attemptTime);
            deliveryRepository.save(delivery);
            log.info(
                    "Notification {} channel {} sent on attempt {}/{} to {}",
                    delivery.eventId(),
                    delivery.channel(),
                    delivery.attemptCount(),
                    maxAttempts,
                    delivery.recipient());
            return;
        }
        if (delivery.status() == com.paylink.notifications.DeliveryStatus.UNDELIVERED) {
            log.error(
                    "Notification {} channel {} marked UNDELIVERED after {} attempts; last error: {}",
                    delivery.eventId(),
                    delivery.channel(),
                    delivery.attemptCount(),
                    delivery.lastError());
        }
    }

    private void send(NotificationDelivery delivery) {
        if (delivery.channel() == NotificationChannel.SMS) {
            smsSender.send(delivery.recipient(), delivery.body());
        } else {
            pushSender.send(delivery.recipient(), delivery.body());
        }
    }

    private static String describe(RuntimeException ex) {
        String message = ex.getMessage();
        String description =
                message == null || message.isBlank()
                        ? ex.getClass().getSimpleName()
                        : ex.getClass().getSimpleName() + ": " + message;
        return description.length() <= MAX_ERROR_LENGTH
                ? description
                : description.substring(0, MAX_ERROR_LENGTH);
    }

    private record PreparedNotification(String recipient, String body) {}
}
