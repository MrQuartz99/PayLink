package com.paylink.fees.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.catalog.CatalogService;
import com.paylink.catalog.ServiceInfo;
import com.paylink.fees.domain.FeeRule;
import com.paylink.fees.domain.FeeRuleRepository;
import com.paylink.fees.domain.FeeTier;
import com.paylink.fees.domain.FeeType;
import com.paylink.fees.domain.Promotion;
import com.paylink.fees.domain.PromotionRepository;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FeeCalculationServiceTest {

    private static final UUID BILLER_ID = UUID.fromString("11111111-0000-4000-8000-000000000001");
    private static final UUID SERVICE_ID = UUID.fromString("22222222-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    private FeeRuleRepository feeRuleRepository;
    private PromotionRepository promotionRepository;
    private CatalogService catalogService;
    private FeeCalculationService service;

    @BeforeEach
    void setUp() {
        feeRuleRepository = mock(FeeRuleRepository.class);
        promotionRepository = mock(PromotionRepository.class);
        catalogService = mock(CatalogService.class);
        service =
                new FeeCalculationService(
                        feeRuleRepository,
                        promotionRepository,
                        catalogService,
                        new FeesProperties(new BigDecimal("0.40"), new BigDecimal("2.50")));
    }

    @Test
    void quotesConfiguredRuleWhenNoPromotionIsActive() {
        FeeRule fixedRule =
                new FeeRule(
                        UUID.randomUUID(),
                        SERVICE_ID,
                        FeeType.FIXED,
                        Money.of("2.50"),
                        null,
                        null,
                        true,
                        List.of());
        when(feeRuleRepository.findActiveByServiceId(SERVICE_ID))
                .thenReturn(Optional.of(fixedRule));
        when(catalogService.getService(SERVICE_ID)).thenReturn(serviceInfo());
        when(promotionRepository.findActiveByBillerId(BILLER_ID)).thenReturn(List.of());

        Money fee = service.quote(SERVICE_ID, Money.of("350.00"), NOW);

        assertThat(fee).isEqualTo(Money.of("2.50"));
    }

    @Test
    void appliesActivePromotionOverBaseRule() {
        FeeRule tieredRule =
                new FeeRule(
                        UUID.randomUUID(),
                        SERVICE_ID,
                        FeeType.TIERED,
                        null,
                        null,
                        null,
                        true,
                        List.of(
                                new FeeTier(Money.of("200.00"), Money.of("2.00")),
                                new FeeTier(null, Money.of("4.00"))));
        Promotion promo =
                new Promotion(
                        UUID.randomUUID(),
                        BILLER_ID,
                        "Winter Promo",
                        Instant.parse("2026-12-01T00:00:00Z"),
                        Instant.parse("2026-12-31T23:59:59Z"),
                        true);
        when(feeRuleRepository.findActiveByServiceId(SERVICE_ID))
                .thenReturn(Optional.of(tieredRule));
        when(catalogService.getService(SERVICE_ID)).thenReturn(serviceInfo());
        when(promotionRepository.findActiveByBillerId(BILLER_ID)).thenReturn(List.of(promo));

        Money fee = service.quote(SERVICE_ID, Money.of("350.00"), NOW);

        assertThat(fee).isEqualTo(Money.zero());
    }

    @Test
    void fallsBackToDefaultFixedFeeWhenRuleAndCatalogServiceAreMissing() {
        UUID unknownServiceId = UUID.randomUUID();
        when(feeRuleRepository.findActiveByServiceId(unknownServiceId))
                .thenReturn(Optional.empty());
        when(catalogService.getService(unknownServiceId))
                .thenThrow(new NotFoundException("SERVICE_NOT_FOUND", "missing"));

        Money fee = service.quote(unknownServiceId, Money.of("350.00"), NOW);

        assertThat(fee).isEqualTo(Money.of("2.50"));
        verifyNoInteractions(promotionRepository);
    }

    @Test
    void calculatesConfiguredCommissionAndRejectsNegativeFee() {
        assertThat(service.commissionFor(Money.of("2.50"))).isEqualTo(Money.of("1.00"));
        assertThatThrownBy(() -> service.commissionFor(Money.of("-1.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static ServiceInfo serviceInfo() {
        return new ServiceInfo(
                SERVICE_ID,
                BILLER_ID,
                "ELECTROCO",
                "ELECTRICITY_BILL",
                "Electricity Bill",
                Money.of("5.00"),
                Money.of("10000.00"),
                true,
                true,
                List.of());
    }
}
