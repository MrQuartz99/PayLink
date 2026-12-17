package com.paylink.fraud.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.audit.AuditEntry;
import com.paylink.audit.AuditTestConfiguration;
import com.paylink.audit.FakeAuditService;
import com.paylink.fraud.InMemoryFraudSettingRepository;
import com.paylink.fraud.application.FraudAdminService;
import com.paylink.fraud.application.FraudProperties;
import com.paylink.fraud.domain.FraudSettingRepository;
import com.paylink.shared.security.PayLinkUser;
import com.paylink.shared.security.SecurityConfig;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** MockMvc tests for FR-24 admin fraud-limit endpoints, validation, audit and roles. */
@WebMvcTest(AdminLimitsController.class)
@Import({
    SecurityConfig.class,
    FraudAdminService.class,
    AuditTestConfiguration.class,
    AdminLimitsControllerTest.Beans.class
})
class AdminLimitsControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private FakeAuditService fakeAuditService;
    @Autowired private FraudSettingRepository settingRepository;

    @MockitoBean private UserDetailsService userDetailsService;

    @TestConfiguration(proxyBeanMethods = false)
    static class Beans {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        FraudSettingRepository fraudSettingRepository() {
            return new InMemoryFraudSettingRepository();
        }

        @Bean
        FraudProperties fraudProperties() {
            return new FraudProperties(
                    new BigDecimal("5.00"),
                    new BigDecimal("10000.00"),
                    new BigDecimal("5000.00"),
                    new BigDecimal("30000.00"),
                    Duration.ofSeconds(60),
                    5,
                    Duration.ofMinutes(10));
        }
    }

    @BeforeEach
    void setUp() {
        fakeAuditService.clear();
        ((InMemoryFraudSettingRepository) settingRepository).clear();
        String hash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("demo");
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("customer"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000001"),
                                "customer",
                                hash,
                                "CUSTOMER",
                                "Nadia Hassan"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("agent"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000002"),
                                "agent",
                                hash,
                                "AGENT",
                                "Karim Adel"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("support"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000003"),
                                "support",
                                hash,
                                "SUPPORT",
                                "Salma Nabil"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("admin"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000004"),
                                "admin",
                                hash,
                                "ADMIN",
                                "Tarek Mansour"));
    }

    @Test
    void getLimitsReturnsEffectiveDefaultsForAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/admin/limits").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.singlePaymentMin").value("5.00"))
                .andExpect(jsonPath("$.singlePaymentMax").value("10000.00"))
                .andExpect(jsonPath("$.dailyLimitBasic").value("5000.00"))
                .andExpect(jsonPath("$.dailyLimitVerified").value("30000.00"))
                .andExpect(jsonPath("$.velocityWindowSeconds").value(60))
                .andExpect(jsonPath("$.velocityMaxPayments").value(5))
                .andExpect(jsonPath("$.velocityBlockMinutes").value(10));
    }

    @Test
    void putLimitsUpdatesImmediatelyAuditsAndRejectsInvalidValues() throws Exception {
        String validBody =
                """
                {
                  "singlePaymentMin": "10.00",
                  "singlePaymentMax": "5000.00",
                  "dailyLimitBasic": "1000.00",
                  "dailyLimitVerified": "20000.00",
                  "velocityWindowSeconds": 30,
                  "velocityMaxPayments": 3,
                  "velocityBlockMinutes": 15,
                  "reason": "Regulatory daily limit update"
                }
                """;
        mockMvc.perform(
                        put("/api/v1/admin/limits")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.singlePaymentMin").value("10.00"))
                .andExpect(jsonPath("$.singlePaymentMax").value("5000.00"))
                .andExpect(jsonPath("$.dailyLimitBasic").value("1000.00"))
                .andExpect(jsonPath("$.dailyLimitVerified").value("20000.00"))
                .andExpect(jsonPath("$.velocityWindowSeconds").value(30))
                .andExpect(jsonPath("$.velocityMaxPayments").value(3))
                .andExpect(jsonPath("$.velocityBlockMinutes").value(15));

        mockMvc.perform(get("/api/v1/admin/limits").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimitBasic").value("1000.00"))
                .andExpect(jsonPath("$.velocityMaxPayments").value(3));

        List<AuditEntry> entries = fakeAuditService.entries();
        assertThat(entries).hasSize(1);
        AuditEntry audit = entries.get(0);
        assertThat(audit.actor()).isEqualTo("admin");
        assertThat(audit.actorRole()).isEqualTo("ADMIN");
        assertThat(audit.action()).isEqualTo("LIMITS_UPDATED");
        assertThat(audit.entityType()).isEqualTo("FRAUD_SETTING");
        assertThat(audit.reason()).isEqualTo("Regulatory daily limit update");
        assertThat(audit.occurredAt()).isEqualTo(NOW);

        String invalidBody =
                """
                {
                  "singlePaymentMin": "9000.00",
                  "singlePaymentMax": "100.00",
                  "dailyLimitBasic": "1000.00",
                  "dailyLimitVerified": "20000.00",
                  "velocityWindowSeconds": 30,
                  "velocityMaxPayments": 3,
                  "velocityBlockMinutes": 15,
                  "reason": "bad range"
                }
                """;
        mockMvc.perform(
                        put("/api/v1/admin/limits")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidBody))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));

        String missingField =
                """
                {
                  "singlePaymentMin": "10.00",
                  "singlePaymentMax": "5000.00",
                  "dailyLimitVerified": "20000.00",
                  "velocityWindowSeconds": 30,
                  "velocityMaxPayments": 3,
                  "velocityBlockMinutes": 15
                }
                """;
        mockMvc.perform(
                        put("/api/v1/admin/limits")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(missingField))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));

        assertThat(fakeAuditService.entries()).hasSize(1);
        assertThat(settingRepository.findAllSettings())
                .containsEntry("daily_limit_basic", "1000.00")
                .doesNotContainKey("unexpected");
    }

    @Test
    void nonAdminsAreForbiddenOnGetAndPutWithoutAudit() throws Exception {
        String body =
                """
                {
                  "singlePaymentMin": "10.00",
                  "singlePaymentMax": "5000.00",
                  "dailyLimitBasic": "1000.00",
                  "dailyLimitVerified": "20000.00",
                  "velocityWindowSeconds": 30,
                  "velocityMaxPayments": 3,
                  "velocityBlockMinutes": 15
                }
                """;
        for (String forbiddenUser : List.of("support", "agent", "customer")) {
            mockMvc.perform(get("/api/v1/admin/limits").with(httpBasic(forbiddenUser, "demo")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mockMvc.perform(
                            put("/api/v1/admin/limits")
                                    .with(httpBasic(forbiddenUser, "demo"))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        assertThat(fakeAuditService.entries()).isEmpty();
        assertThat(settingRepository.findAllSettings()).isEmpty();
    }
}
