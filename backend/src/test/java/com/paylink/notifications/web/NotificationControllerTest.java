package com.paylink.notifications.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.NotificationTemplateCodes;
import com.paylink.notifications.NotificationTestSupport;
import com.paylink.notifications.application.NotificationReadService;
import com.paylink.notifications.application.NotificationsProperties;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationDeliveryRepository;
import com.paylink.shared.security.PayLinkUser;
import com.paylink.shared.security.SecurityConfig;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** MockMvc tests for the customer notification inbox: ownership, paging, filters and roles. */
@WebMvcTest(NotificationController.class)
@Import({
    SecurityConfig.class,
    NotificationReadService.class,
    NotificationControllerTest.Beans.class
})
class NotificationControllerTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("33333333-0000-4000-8000-000000000001");
    private static final UUID OTHER_CUSTOMER_ID =
            UUID.fromString("33333333-0000-4000-8000-000000000009");

    @Autowired private MockMvc mockMvc;
    @Autowired private NotificationDeliveryRepository deliveryRepository;

    @MockitoBean private UserDetailsService userDetailsService;

    @TestConfiguration(proxyBeanMethods = false)
    static class Beans {
        @Bean
        NotificationDeliveryRepository notificationDeliveryRepository() {
            return new NotificationTestSupport.InMemoryDeliveryRepository();
        }

        @Bean
        NotificationsProperties notificationsProperties() {
            return NotificationTestSupport.properties(false);
        }
    }

    @BeforeEach
    void setUp() {
        ((NotificationTestSupport.InMemoryDeliveryRepository) deliveryRepository).clear();
        String hash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("demo");
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("customer"))
                .thenReturn(new PayLinkUser(CUSTOMER_ID, "customer", hash, "CUSTOMER", "Nadia"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("support"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000003"),
                                "support",
                                hash,
                                "SUPPORT",
                                "Salma Nabil"));
        seed(CUSTOMER_ID, NotificationChannel.SMS, "2026-12-16T09:00:00Z", "PAY-OLD");
        seed(CUSTOMER_ID, NotificationChannel.PUSH, "2026-12-16T10:00:00Z", "PAY-MID");
        seed(CUSTOMER_ID, NotificationChannel.SMS, "2026-12-16T11:00:00Z", "PAY-NEW");
        seed(OTHER_CUSTOMER_ID, NotificationChannel.SMS, "2026-12-16T12:00:00Z", "PAY-OTHER");
    }

    @Test
    void customerSeesOnlyOwnNotificationsNewestFirst() throws Exception {
        mockMvc.perform(get("/api/v1/notifications").with(httpBasic("customer", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].paymentRef").value("PAY-NEW"))
                .andExpect(jsonPath("$.items[1].paymentRef").value("PAY-MID"))
                .andExpect(jsonPath("$.items[2].paymentRef").value("PAY-OLD"))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"))
                .andExpect(jsonPath("$.items[0].attempts").value(0));
    }

    @Test
    void responseNeverExposesRecipientOrProviderError() throws Exception {
        String body =
                mockMvc.perform(get("/api/v1/notifications").with(httpBasic("customer", "demo")))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        assertThat(body).doesNotContain("recipient").doesNotContain("lastError");
        assertThat(body).doesNotContain("+20");
    }

    @Test
    void channelFilterReturnsOnlyThatChannel() throws Exception {
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("channel", "PUSH")
                                .with(httpBasic("customer", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].channel").value("PUSH"))
                .andExpect(jsonPath("$.items[0].paymentRef").value("PAY-MID"));
    }

    @Test
    void unknownChannelIsRejectedWithValidationProblem() throws Exception {
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("channel", "EMAIL")
                                .with(httpBasic("customer", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void negativePageIsRejected() throws Exception {
        mockMvc.perform(
                        get("/api/v1/notifications")
                                .param("page", "-1")
                                .with(httpBasic("customer", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void supportIsForbiddenAndAnonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/notifications").with(httpBasic("support", "demo")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
    }

    private void seed(UUID customerId, NotificationChannel channel, String createdAt, String ref) {
        deliveryRepository.save(
                NotificationDelivery.pending(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "PAYMENT_COMPLETED",
                        ref,
                        customerId,
                        "+201001234567",
                        channel,
                        NotificationTemplateCodes.PAYMENT_COMPLETED,
                        "Payment " + ref + " completed.",
                        Instant.parse(createdAt)));
    }
}
