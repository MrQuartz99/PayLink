package com.paylink.accounts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class CustomerApplicationServiceBlockTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("33333333-0000-4000-8000-000000000001");
    private static final UUID WALLET_ID = UUID.fromString("33333333-0000-4000-8000-000000000101");
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private CustomerJpaRepository customerRepository;
    private WalletRepository walletRepository;
    private List<Object> publishedEvents;
    private CustomerApplicationService service;

    @BeforeEach
    void setUp() {
        customerRepository = mock(CustomerJpaRepository.class);
        walletRepository = mock(WalletRepository.class);
        publishedEvents = new ArrayList<>();
        ApplicationEventPublisher publisher = publishedEvents::add;
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service =
                new CustomerApplicationService(
                        customerRepository, walletRepository, publisher, clock);
        when(walletRepository.walletIdOfOwner(CUSTOMER_ID)).thenReturn(Optional.of(WALLET_ID));
    }

    @Test
    void blockPersistsIndefiniteBlockPublishesAuditAndReturnsUpdatedProfile() {
        when(customerRepository.updateBlockedUntil(CUSTOMER_ID, CustomerService.MANUAL_BLOCK_UNTIL))
                .thenReturn(1);
        when(customerRepository.findById(CUSTOMER_ID))
                .thenReturn(Optional.of(customerEntity(CustomerService.MANUAL_BLOCK_UNTIL)));

        CustomerProfile profile =
                service.block(CUSTOMER_ID, "Suspected fraud", "support", "SUPPORT");

        assertThat(profile.id()).isEqualTo(CUSTOMER_ID);
        assertThat(profile.blockedUntil()).isEqualTo(CustomerService.MANUAL_BLOCK_UNTIL);
        assertThat(publishedEvents).hasSize(1);
        AdminActionPerformed event = (AdminActionPerformed) publishedEvents.get(0);
        assertThat(event.actor()).isEqualTo("support");
        assertThat(event.actorRole()).isEqualTo("SUPPORT");
        assertThat(event.action()).isEqualTo("CUSTOMER_BLOCKED");
        assertThat(event.entityType()).isEqualTo("CUSTOMER");
        assertThat(event.entityId()).isEqualTo(CUSTOMER_ID.toString());
        assertThat(event.reason()).isEqualTo("Suspected fraud");
        assertThat(event.occurredAt()).isEqualTo(NOW);
    }

    @Test
    void unblockClearsBlockPublishesAuditAndReturnsActiveProfile() {
        when(customerRepository.updateBlockedUntil(CUSTOMER_ID, null)).thenReturn(1);
        when(customerRepository.findById(CUSTOMER_ID))
                .thenReturn(Optional.of(customerEntity(null)));

        CustomerProfile profile =
                service.unblock(CUSTOMER_ID, "Customer verified", "admin", "ADMIN");

        assertThat(profile.blockedUntil()).isNull();
        assertThat(publishedEvents).hasSize(1);
        AdminActionPerformed event = (AdminActionPerformed) publishedEvents.get(0);
        assertThat(event.actor()).isEqualTo("admin");
        assertThat(event.actorRole()).isEqualTo("ADMIN");
        assertThat(event.action()).isEqualTo("CUSTOMER_UNBLOCKED");
        assertThat(event.reason()).isEqualTo("Customer verified");
        verify(customerRepository).updateBlockedUntil(eq(CUSTOMER_ID), isNull());
    }

    @Test
    void blankReasonIsRejectedBeforeAnyChangeOrAudit() {
        assertThatThrownBy(() -> service.block(CUSTOMER_ID, " ", "support", "SUPPORT"))
                .isInstanceOfSatisfying(
                        BusinessRuleException.class,
                        e -> assertThat(e.code()).isEqualTo("REASON_REQUIRED"));

        verifyNoInteractions(customerRepository, walletRepository);
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    void unknownCustomerIsNotFoundWithoutAudit() {
        when(customerRepository.updateBlockedUntil(
                        eq(CUSTOMER_ID), eq(CustomerService.MANUAL_BLOCK_UNTIL)))
                .thenReturn(0);

        assertThatThrownBy(
                        () -> service.block(CUSTOMER_ID, "Suspected fraud", "support", "SUPPORT"))
                .isInstanceOfSatisfying(
                        NotFoundException.class,
                        e -> assertThat(e.code()).isEqualTo("CUSTOMER_NOT_FOUND"));

        verify(customerRepository, never()).findById(CUSTOMER_ID);
        assertThat(publishedEvents).isEmpty();
    }

    private static CustomerEntity customerEntity(Instant blockedUntil) {
        return new CustomerEntity(
                CUSTOMER_ID,
                "Nadia Hassan",
                "01012345678",
                "nadia@example.com",
                VerificationLevel.BASIC,
                blockedUntil,
                Instant.parse("2026-01-01T00:00:00Z"));
    }
}
