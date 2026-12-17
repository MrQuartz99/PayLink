package com.paylink.fees.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.audit.AuditEntry;
import com.paylink.audit.AuditTestConfiguration;
import com.paylink.audit.FakeAuditService;
import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.BillerInfo;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.ServiceInfo;
import com.paylink.fees.InMemoryFeeRepositories;
import com.paylink.fees.application.FeeAdminService;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.FeeType;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionRepository;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import com.paylink.shared.security.PayLinkUser;
import com.paylink.shared.security.SecurityConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** MockMvc tests for FR-24 admin fee/promotion endpoints, validation, audit and roles. */
@WebMvcTest(AdminFeesController.class)
@Import({
    SecurityConfig.class,
    FeeAdminService.class,
    AuditTestConfiguration.class,
    AdminFeesControllerTest.ClockConfig.class,
    AdminFeesControllerTest.RepositoryConfig.class
})
class AdminFeesControllerTest {

    private static final UUID BILLER_ID = UUID.fromString("11111111-0000-4000-8000-000000000001");
    private static final UUID SERVICE_ID = UUID.fromString("22222222-0000-4000-8000-000000000001");
    private static final UUID OTHER_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    private static final UUID RULE_ID = UUID.fromString("77777777-0000-4000-8000-000000000001");
    private static final UUID PROMO_ID = UUID.fromString("88888888-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private FakeAuditService fakeAuditService;
    @Autowired private FeeRuleRepository feeRuleRepository;
    @Autowired private PromotionRepository promotionRepository;

    @MockitoBean private CatalogService catalogService;
    @MockitoBean private UserDetailsService userDetailsService;

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RepositoryConfig {
        @Bean
        FeeRuleRepository feeRuleRepository() {
            return new InMemoryFeeRepositories.Rules();
        }

        @Bean
        PromotionRepository promotionRepository() {
            return new InMemoryFeeRepositories.Promotions();
        }
    }

    @BeforeEach
    void setUp() {
        fakeAuditService.clear();
        ((InMemoryFeeRepositories.Rules) feeRuleRepository).clear();
        ((InMemoryFeeRepositories.Promotions) promotionRepository).clear();
        mockUsers();
        ServiceInfo electricity = serviceInfo(SERVICE_ID, "ELECTRICITY_BILL");
        ServiceInfo water = serviceInfo(OTHER_SERVICE_ID, "WATER_BILL");
        Map<UUID, ServiceInfo> services = Map.of(SERVICE_ID, electricity, OTHER_SERVICE_ID, water);
        when(catalogService.getService(any(UUID.class)))
                .thenAnswer(
                        invocation -> {
                            ServiceInfo info = services.get(invocation.getArgument(0));
                            if (info == null) {
                                throw new NotFoundException("SERVICE_NOT_FOUND", "missing");
                            }
                            return info;
                        });
        when(catalogService.activeBillers())
                .thenReturn(
                        List.of(
                                new BillerInfo(
                                        BILLER_ID,
                                        "ELECTROCO",
                                        "ElectroCo",
                                        BillerCategory.ELECTRICITY,
                                        List.of(electricity, water))));
    }

    private void mockUsers() {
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
    void listReturnsRulesAndPromotionsForAdminAndForbidsOtherRoles() throws Exception {
        feeRuleRepository.save(
                new FeeRule(
                        RULE_ID,
                        SERVICE_ID,
                        FeeType.FIXED,
                        Money.of("2.50"),
                        null,
                        null,
                        true,
                        List.of()));
        promotionRepository.save(
                new Promotion(
                        PROMO_ID,
                        BILLER_ID,
                        "New Year promo",
                        Instant.parse("2026-01-01T00:00:00Z"),
                        Instant.parse("2026-01-31T23:59:59Z"),
                        true));

        mockMvc.perform(get("/api/v1/admin/fees").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rules[0].id").value(RULE_ID.toString()))
                .andExpect(jsonPath("$.rules[0].serviceId").value(SERVICE_ID.toString()))
                .andExpect(jsonPath("$.rules[0].serviceCode").value("ELECTRICITY_BILL"))
                .andExpect(jsonPath("$.rules[0].type").value("FIXED"))
                .andExpect(jsonPath("$.rules[0].fixedAmount").value("2.50"))
                .andExpect(jsonPath("$.rules[0].active").value(true))
                .andExpect(jsonPath("$.promotions[0].id").value(PROMO_ID.toString()))
                .andExpect(jsonPath("$.promotions[0].billerId").value(BILLER_ID.toString()))
                .andExpect(jsonPath("$.promotions[0].name").value("New Year promo"))
                .andExpect(jsonPath("$.promotions[0].startsAt").value("2026-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.promotions[0].active").value(true));

        for (String forbiddenUser : List.of("support", "agent", "customer")) {
            mockMvc.perform(get("/api/v1/admin/fees").with(httpBasic(forbiddenUser, "demo")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Test
    void createFeeRuleReturns201AuditsAndRejectsInvalidOrDuplicate() throws Exception {
        String body = fixedBody(SERVICE_ID, "2.50", "Raise fee for Q1");
        mockMvc.perform(
                        post("/api/v1/admin/fees")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.serviceId").value(SERVICE_ID.toString()))
                .andExpect(jsonPath("$.serviceCode").value("ELECTRICITY_BILL"))
                .andExpect(jsonPath("$.type").value("FIXED"))
                .andExpect(jsonPath("$.fixedAmount").value("2.50"))
                .andExpect(jsonPath("$.active").value(true));

        assertThat(fakeAuditService.entries()).hasSize(1);
        AuditEntry audit = fakeAuditService.entries().get(0);
        assertThat(audit.actor()).isEqualTo("admin");
        assertThat(audit.actorRole()).isEqualTo("ADMIN");
        assertThat(audit.action()).isEqualTo("FEE_RULE_CREATED");
        assertThat(audit.entityType()).isEqualTo("FEE_RULE");
        assertThat(audit.reason()).isEqualTo("Raise fee for Q1");
        assertThat(audit.occurredAt()).isEqualTo(NOW);

        mockMvc.perform(
                        post("/api/v1/admin/fees")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(fixedBody(OTHER_SERVICE_ID, "-1.00", "bad")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_FEE_RULE"));

        mockMvc.perform(
                        post("/api/v1/admin/fees")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(fixedBody(SERVICE_ID, "3.00", "duplicate")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FEE_RULE_ALREADY_EXISTS"));

        mockMvc.perform(
                        post("/api/v1/admin/fees")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"FIXED\",\"fixedAmount\":\"2.50\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertThat(fakeAuditService.entries()).hasSize(1);
        assertThat(feeRuleRepository.findAllRules()).hasSize(1);
    }

    @Test
    void updateFeeRuleAndUnknownIdError() throws Exception {
        mockMvc.perform(
                        post("/api/v1/admin/fees")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(fixedBody(SERVICE_ID, "2.50", "Base")))
                .andExpect(status().isCreated());
        UUID ruleId = feeRuleRepository.findAllRules().get(0).id();

        String updateBody =
                """
                {
                  "serviceId": "%s",
                  "type": "TIERED",
                  "tiers": [
                    {"upTo": "200.00", "fee": "2.00"},
                    {"upTo": null, "fee": "4.00"}
                  ],
                  "active": true,
                  "reason": "Tiered pricing"
                }
                """
                        .formatted(SERVICE_ID);
        mockMvc.perform(
                        put("/api/v1/admin/fees/" + ruleId)
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ruleId.toString()))
                .andExpect(jsonPath("$.type").value("TIERED"))
                .andExpect(jsonPath("$.tiers[0].upTo").value("200.00"))
                .andExpect(jsonPath("$.tiers[0].fee").value("2.00"))
                .andExpect(jsonPath("$.tiers[1].fee").value("4.00"));

        assertThat(fakeAuditService.entries()).hasSize(2);
        assertThat(fakeAuditService.entries().get(1).action()).isEqualTo("FEE_RULE_UPDATED");
        assertThat(fakeAuditService.entries().get(1).reason()).isEqualTo("Tiered pricing");

        mockMvc.perform(
                        put("/api/v1/admin/fees/" + UUID.randomUUID())
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(fixedBody(SERVICE_ID, "2.00", "missing")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FEE_RULE_NOT_FOUND"));
    }

    @Test
    void createAndUpdatePromotionValidateWindowAndAudit() throws Exception {
        String createBody =
                """
                {
                  "billerId": "%s",
                  "name": "December zero fee",
                  "startsAt": "2026-12-01T00:00:00Z",
                  "endsAt": "2026-12-31T23:59:59Z",
                  "active": true,
                  "reason": "Holiday promotion"
                }
                """
                        .formatted(BILLER_ID);
        mockMvc.perform(
                        post("/api/v1/admin/fees/promotions")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.billerId").value(BILLER_ID.toString()))
                .andExpect(jsonPath("$.name").value("December zero fee"))
                .andExpect(jsonPath("$.startsAt").value("2026-12-01T00:00:00Z"))
                .andExpect(jsonPath("$.endsAt").value("2026-12-31T23:59:59Z"))
                .andExpect(jsonPath("$.active").value(true));

        UUID promoId = promotionRepository.findAllPromotions().get(0).id();
        String updateBody =
                """
                {
                  "billerId": "%s",
                  "name": "December zero fee",
                  "startsAt": "2026-12-01T00:00:00Z",
                  "endsAt": "2026-12-31T23:59:59Z",
                  "active": false,
                  "reason": "Paused"
                }
                """
                        .formatted(BILLER_ID);
        mockMvc.perform(
                        put("/api/v1/admin/fees/promotions/" + promoId)
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(promoId.toString()))
                .andExpect(jsonPath("$.active").value(false));

        String backwards =
                """
                {
                  "billerId": "%s",
                  "name": "Bad window",
                  "startsAt": "2026-12-31T00:00:00Z",
                  "endsAt": "2026-12-01T00:00:00Z"
                }
                """
                        .formatted(BILLER_ID);
        mockMvc.perform(
                        post("/api/v1/admin/fees/promotions")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(backwards))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INVALID_PROMOTION"));

        assertThat(fakeAuditService.entries()).hasSize(2);
        assertThat(fakeAuditService.entries().get(0).action()).isEqualTo("PROMOTION_CREATED");
        assertThat(fakeAuditService.entries().get(0).reason()).isEqualTo("Holiday promotion");
        assertThat(fakeAuditService.entries().get(1).action()).isEqualTo("PROMOTION_UPDATED");
        assertThat(promotionRepository.findAllPromotions()).hasSize(1);
    }

    @Test
    void nonAdminsAreForbiddenOnAllFeeWriteEndpointsWithoutAudit() throws Exception {
        feeRuleRepository.save(
                new FeeRule(
                        RULE_ID,
                        SERVICE_ID,
                        FeeType.FIXED,
                        Money.of("2.50"),
                        null,
                        null,
                        true,
                        List.of()));
        promotionRepository.save(
                new Promotion(
                        PROMO_ID,
                        BILLER_ID,
                        "Existing",
                        Instant.parse("2026-12-01T00:00:00Z"),
                        Instant.parse("2026-12-31T23:59:59Z"),
                        true));

        List<MockHttpServletRequestBuilder> requests =
                List.of(
                        post("/api/v1/admin/fees")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(fixedBody(SERVICE_ID, "2.50", "x")),
                        put("/api/v1/admin/fees/" + RULE_ID)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(fixedBody(OTHER_SERVICE_ID, "2.50", "x")),
                        post("/api/v1/admin/fees/promotions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"billerId\":\""
                                                + BILLER_ID
                                                + "\",\"name\":\"x\",\"startsAt\":\"2026-12-01T00:00:00Z\",\"endsAt\":\"2026-12-31T00:00:00Z\"}"),
                        put("/api/v1/admin/fees/promotions/" + PROMO_ID)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"billerId\":\""
                                                + BILLER_ID
                                                + "\",\"name\":\"x\",\"startsAt\":\"2026-12-01T00:00:00Z\",\"endsAt\":\"2026-12-31T00:00:00Z\"}"));
        for (String forbiddenUser : List.of("support", "agent", "customer")) {
            for (MockHttpServletRequestBuilder request : requests) {
                mockMvc.perform(request.with(httpBasic(forbiddenUser, "demo")))
                        .andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            }
        }
        assertThat(fakeAuditService.entries()).isEmpty();
        assertThat(feeRuleRepository.findAllRules().get(0).fixedAmount())
                .isEqualTo(Money.of("2.50"));
        assertThat(promotionRepository.findPromotionById(PROMO_ID).orElseThrow().active()).isTrue();
    }

    private static String fixedBody(UUID serviceId, String amount, String reason) {
        return """
                {
                  "serviceId": "%s",
                  "type": "FIXED",
                  "fixedAmount": "%s",
                  "active": true,
                  "reason": "%s"
                }
                """
                .formatted(serviceId, amount, reason);
    }

    private static ServiceInfo serviceInfo(UUID id, String code) {
        return new ServiceInfo(
                id,
                BILLER_ID,
                "ELECTROCO",
                code,
                "Service " + code,
                Money.of("5.00"),
                Money.of("10000.00"),
                true,
                true,
                List.of());
    }
}
