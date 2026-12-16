package com.paylink.fees.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paylink.audit.AdminActionPerformed;
import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.BillerInfo;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.ServiceInfo;
import com.paylink.fees.InMemoryFeeRepositories;
import com.paylink.fees.application.FeeAdminService.FeeRuleCommand;
import com.paylink.fees.application.FeeAdminService.FeeRuleView;
import com.paylink.fees.application.FeeAdminService.FeeTierCommand;
import com.paylink.fees.application.FeeAdminService.PromotionCommand;
import com.paylink.fees.domain.FeeType;
import com.paylink.fees.domain.Promotion;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** FR-24 service tests: validation, audit and immediate runtime fee/promotion changes. */
class FeeAdminServiceTest {

    private static final UUID BILLER_ID = UUID.fromString("11111111-0000-4000-8000-000000000001");
    private static final UUID SERVICE_ID = UUID.fromString("22222222-0000-4000-8000-000000000001");
    private static final UUID OTHER_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private InMemoryFeeRepositories.Rules rules;
    private InMemoryFeeRepositories.Promotions promotions;
    private CatalogService catalogService;
    private List<Object> events;
    private FeeAdminService admin;
    private FeeCalculationService calculation;

    @BeforeEach
    void setUp() {
        rules = new InMemoryFeeRepositories.Rules();
        promotions = new InMemoryFeeRepositories.Promotions();
        catalogService = mock(CatalogService.class);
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
        events = new ArrayList<>();
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        admin = new FeeAdminService(rules, promotions, catalogService, events::add, clock);
        calculation =
                new FeeCalculationService(
                        rules,
                        promotions,
                        catalogService,
                        new FeesProperties(new BigDecimal("0.40"), new BigDecimal("2.50")));
    }

    @Test
    void createUpdateFeeRuleTakesEffectImmediatelyForQuotesAndAuditsEachChange() {
        assertThat(calculation.quote(SERVICE_ID, Money.of("350.00"), NOW))
                .isEqualTo(Money.of("2.50"));

        FeeRuleView created =
                admin.createFeeRule(
                        fixedRule(SERVICE_ID, "3.25", "Raise fee for Q1"), "admin", "ADMIN");
        assertThat(created.serviceCode()).isEqualTo("ELECTRICITY_BILL");
        assertThat(created.rule().type()).isEqualTo(FeeType.FIXED);
        assertThat(calculation.quote(SERVICE_ID, Money.of("350.00"), NOW))
                .isEqualTo(Money.of("3.25"));

        FeeRuleView percentage =
                admin.updateFeeRule(
                        created.rule().id(),
                        new FeeRuleCommand(
                                SERVICE_ID,
                                "PERCENTAGE",
                                null,
                                "0.02",
                                "1.50",
                                null,
                                true,
                                "Switch to percentage"),
                        "admin",
                        "ADMIN");
        assertThat(percentage.rule().type()).isEqualTo(FeeType.PERCENTAGE);
        assertThat(calculation.quote(SERVICE_ID, Money.of("50.00"), NOW))
                .isEqualTo(Money.of("1.50"));
        assertThat(calculation.quote(SERVICE_ID, Money.of("100.00"), NOW))
                .isEqualTo(Money.of("2.00"));

        admin.updateFeeRule(
                created.rule().id(),
                new FeeRuleCommand(
                        SERVICE_ID,
                        "TIERED",
                        null,
                        null,
                        null,
                        List.of(
                                new FeeTierCommand("200.00", "2.00"),
                                new FeeTierCommand(null, "4.00")),
                        true,
                        "Tiered pricing"),
                "admin",
                "ADMIN");
        assertThat(calculation.quote(SERVICE_ID, Money.of("100.00"), NOW))
                .isEqualTo(Money.of("2.00"));
        assertThat(calculation.quote(SERVICE_ID, Money.of("350.00"), NOW))
                .isEqualTo(Money.of("4.00"));

        assertThat(admin.listFeeRules()).hasSize(1);
        assertThat(admin.listFeeRules().get(0).serviceCode()).isEqualTo("ELECTRICITY_BILL");

        assertThat(events).hasSize(3);
        AdminActionPerformed createEvent = (AdminActionPerformed) events.get(0);
        assertThat(createEvent.actor()).isEqualTo("admin");
        assertThat(createEvent.actorRole()).isEqualTo("ADMIN");
        assertThat(createEvent.action()).isEqualTo("FEE_RULE_CREATED");
        assertThat(createEvent.entityType()).isEqualTo("FEE_RULE");
        assertThat(createEvent.entityId()).isEqualTo(created.rule().id().toString());
        assertThat(createEvent.reason()).isEqualTo("Raise fee for Q1");
        assertThat(createEvent.occurredAt()).isEqualTo(NOW);
        assertThat(((AdminActionPerformed) events.get(1)).action()).isEqualTo("FEE_RULE_UPDATED");
        assertThat(((AdminActionPerformed) events.get(2)).reason()).isEqualTo("Tiered pricing");
    }

    @Test
    void promotionCreateAndUpdateTakesEffectImmediatelyForQuotes() {
        admin.createFeeRule(fixedRule(SERVICE_ID, "2.50", "Base fee"), "admin", "ADMIN");
        assertThat(calculation.quote(SERVICE_ID, Money.of("350.00"), NOW))
                .isEqualTo(Money.of("2.50"));

        Promotion created =
                admin.createPromotion(
                        new PromotionCommand(
                                BILLER_ID,
                                "December zero fee",
                                NOW.minusSeconds(86_400),
                                NOW.plusSeconds(86_400),
                                true,
                                "Holiday promo"),
                        "admin",
                        "ADMIN");
        assertThat(calculation.quote(SERVICE_ID, Money.of("350.00"), NOW)).isEqualTo(Money.zero());
        assertThat(admin.listPromotions()).hasSize(1);

        admin.updatePromotion(
                created.id(),
                new PromotionCommand(
                        BILLER_ID,
                        "December zero fee",
                        NOW.minusSeconds(86_400),
                        NOW.plusSeconds(86_400),
                        false,
                        "Paused promo"),
                "admin",
                "ADMIN");
        assertThat(calculation.quote(SERVICE_ID, Money.of("350.00"), NOW))
                .isEqualTo(Money.of("2.50"));

        assertThat(events).hasSize(3);
        AdminActionPerformed promoCreated = (AdminActionPerformed) events.get(1);
        assertThat(promoCreated.action()).isEqualTo("PROMOTION_CREATED");
        assertThat(promoCreated.entityType()).isEqualTo("PROMOTION");
        assertThat(promoCreated.entityId()).isEqualTo(created.id().toString());
        assertThat(promoCreated.reason()).isEqualTo("Holiday promo");
        AdminActionPerformed promoUpdated = (AdminActionPerformed) events.get(2);
        assertThat(promoUpdated.action()).isEqualTo("PROMOTION_UPDATED");
        assertThat(promoUpdated.reason()).isEqualTo("Paused promo");
    }

    @Test
    void invalidFeeRulesAreRejectedAndPreviousConfigurationStaysIntact() {
        assertInvalidFeeRule(
                new FeeRuleCommand(SERVICE_ID, "FIXED", "-1.00", null, null, null, true, "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(SERVICE_ID, "FIXED", null, null, null, null, true, "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(
                        SERVICE_ID, "PERCENTAGE", null, "1.50", "1.00", null, true, "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(
                        SERVICE_ID, "PERCENTAGE", null, "0.01", "-1.00", null, true, "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(SERVICE_ID, "UNKNOWN", null, null, null, null, true, "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(SERVICE_ID, "TIERED", null, null, null, List.of(), true, "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(
                        SERVICE_ID,
                        "TIERED",
                        null,
                        null,
                        null,
                        List.of(
                                new FeeTierCommand("200.00", "2.00"),
                                new FeeTierCommand("200.00", "3.00")),
                        true,
                        "bad"));
        assertInvalidFeeRule(
                new FeeRuleCommand(
                        UUID.randomUUID(), "FIXED", "2.00", null, null, null, true, "bad"));
        assertThat(rules.findAllRules()).isEmpty();
        assertThat(events).isEmpty();

        FeeRuleView existing =
                admin.createFeeRule(fixedRule(SERVICE_ID, "2.50", "Base"), "admin", "ADMIN");

        assertThatThrownBy(
                        () ->
                                admin.createFeeRule(
                                        fixedRule(SERVICE_ID, "3.00", "dup"), "admin", "ADMIN"))
                .isInstanceOfSatisfying(
                        ConflictException.class,
                        e -> assertThat(e.code()).isEqualTo("FEE_RULE_ALREADY_EXISTS"));
        assertThatThrownBy(
                        () ->
                                admin.updateFeeRule(
                                        existing.rule().id(),
                                        fixedRule(SERVICE_ID, "-5.00", "bad"),
                                        "admin",
                                        "ADMIN"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_FEE_RULE"));

        assertThat(rules.findAllRules()).hasSize(1);
        assertThat(rules.findRuleById(existing.rule().id()).orElseThrow().fixedAmount())
                .isEqualTo(Money.of("2.50"));
        assertThat(calculation.quote(SERVICE_ID, Money.of("100.00"), NOW))
                .isEqualTo(Money.of("2.50"));
        assertThat(events).hasSize(1);
    }

    @Test
    void updateMissingFeeRuleIs404AndPromotionValidationRejectsBadWindows() {
        UUID missingRule = UUID.randomUUID();
        assertThatThrownBy(
                        () ->
                                admin.updateFeeRule(
                                        missingRule,
                                        fixedRule(SERVICE_ID, "2.00", "x"),
                                        "admin",
                                        "ADMIN"))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("FEE_RULE_NOT_FOUND"));

        assertThatThrownBy(
                        () ->
                                admin.createPromotion(
                                        new PromotionCommand(
                                                BILLER_ID,
                                                "Backwards",
                                                NOW.plusSeconds(60),
                                                NOW,
                                                true,
                                                "bad"),
                                        "admin",
                                        "ADMIN"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_PROMOTION"));
        assertThatThrownBy(
                        () ->
                                admin.createPromotion(
                                        new PromotionCommand(
                                                UUID.randomUUID(),
                                                "Unknown biller",
                                                NOW,
                                                NOW.plusSeconds(60),
                                                true,
                                                "bad"),
                                        "admin",
                                        "ADMIN"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_PROMOTION"));
        assertThatThrownBy(
                        () ->
                                admin.createPromotion(
                                        new PromotionCommand(
                                                BILLER_ID,
                                                "  ",
                                                NOW,
                                                NOW.plusSeconds(60),
                                                true,
                                                "bad"),
                                        "admin",
                                        "ADMIN"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_PROMOTION"));
        assertThat(promotions.findAllPromotions()).isEmpty();

        Promotion created =
                admin.createPromotion(
                        new PromotionCommand(
                                BILLER_ID, "Valid promo", NOW, NOW.plusSeconds(60), true, " "),
                        "admin",
                        "ADMIN");
        AdminActionPerformed fallbackReason = (AdminActionPerformed) events.get(0);
        assertThat(fallbackReason.reason()).isNotBlank();

        assertThatThrownBy(
                        () ->
                                admin.updatePromotion(
                                        UUID.randomUUID(),
                                        new PromotionCommand(
                                                BILLER_ID,
                                                "Missing",
                                                NOW,
                                                NOW.plusSeconds(60),
                                                true,
                                                "x"),
                                        "admin",
                                        "ADMIN"))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("PROMOTION_NOT_FOUND"));
        assertThat(promotions.findPromotionById(created.id())).isPresent();
    }

    private void assertInvalidFeeRule(FeeRuleCommand command) {
        assertThatThrownBy(() -> admin.createFeeRule(command, "admin", "ADMIN"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("INVALID_FEE_RULE"));
    }

    private static FeeRuleCommand fixedRule(UUID serviceId, String amount, String reason) {
        return new FeeRuleCommand(serviceId, "FIXED", amount, null, null, null, true, reason);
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
