package com.paylink.accounts.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.accounts.CustomerService;
import com.paylink.accounts.VerificationLevel;
import com.paylink.accounts.application.CustomerApplicationService;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.accounts.persistence.CustomerEntity;
import com.paylink.accounts.persistence.CustomerJpaRepository;
import com.paylink.audit.AuditEntry;
import com.paylink.audit.AuditTestConfiguration;
import com.paylink.audit.FakeAuditService;
import com.paylink.shared.security.PayLinkUser;
import com.paylink.shared.security.SecurityConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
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

/** MockMvc tests for FR-21 support block/unblock, validation, audit and role enforcement. */
@WebMvcTest(SupportCustomersController.class)
@Import({
    SecurityConfig.class,
    CustomerApplicationService.class,
    AuditTestConfiguration.class,
    SupportCustomersControllerTest.ClockConfig.class
})
class SupportCustomersControllerTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("33333333-0000-4000-8000-000000000001");
    private static final UUID CUSTOMER_WALLET_ID =
            UUID.fromString("33333333-0000-4000-8000-000000000101");
    private static final UUID UNKNOWN_ID = UUID.fromString("33333333-0000-4000-8000-000000000999");
    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private FakeAuditService fakeAuditService;

    @MockitoBean private CustomerJpaRepository customerRepository;
    @MockitoBean private WalletRepository walletRepository;
    @MockitoBean private UserDetailsService userDetailsService;

    private final AtomicReference<Instant> blockedUntil = new AtomicReference<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @BeforeEach
    void setUp() {
        blockedUntil.set(null);
        fakeAuditService.clear();
        String hash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("demo");
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("customer"))
                .thenReturn(
                        new PayLinkUser(CUSTOMER_ID, "customer", hash, "CUSTOMER", "Nadia Hassan"));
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

        when(customerRepository.updateBlockedUntil(eq(CUSTOMER_ID), nullable(Instant.class)))
                .thenAnswer(
                        invocation -> {
                            blockedUntil.set(invocation.getArgument(1));
                            return 1;
                        });
        when(customerRepository.findById(CUSTOMER_ID))
                .thenAnswer(
                        invocation ->
                                Optional.of(
                                        new CustomerEntity(
                                                CUSTOMER_ID,
                                                "Nadia Hassan",
                                                "01012345678",
                                                "nadia@example.com",
                                                VerificationLevel.BASIC,
                                                blockedUntil.get(),
                                                Instant.parse("2026-01-01T00:00:00Z"))));
        when(walletRepository.walletIdOfOwner(CUSTOMER_ID))
                .thenReturn(Optional.of(CUSTOMER_WALLET_ID));
    }

    @Test
    void supportBlocksThenAdminUnblocksAndBothActionsWriteAuditEntries() throws Exception {
        mockMvc.perform(blockRequest("support", CUSTOMER_ID, "Suspected fraud"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(CUSTOMER_ID.toString()))
                .andExpect(jsonPath("$.blocked").value(true))
                .andExpect(
                        jsonPath("$.blockedUntil")
                                .value(CustomerService.MANUAL_BLOCK_UNTIL.toString()));

        mockMvc.perform(unblockRequest("admin", CUSTOMER_ID, "Cleared after review"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(CUSTOMER_ID.toString()))
                .andExpect(jsonPath("$.blocked").value(false))
                .andExpect(jsonPath("$.blockedUntil").doesNotExist());

        verify(customerRepository)
                .updateBlockedUntil(CUSTOMER_ID, CustomerService.MANUAL_BLOCK_UNTIL);
        verify(customerRepository).updateBlockedUntil(CUSTOMER_ID, null);

        List<AuditEntry> entries = fakeAuditService.entries();
        assertThat(entries).hasSize(2);
        AuditEntry block = entries.get(0);
        assertThat(block.actor()).isEqualTo("support");
        assertThat(block.actorRole()).isEqualTo("SUPPORT");
        assertThat(block.action()).isEqualTo("CUSTOMER_BLOCKED");
        assertThat(block.entityType()).isEqualTo("CUSTOMER");
        assertThat(block.entityId()).isEqualTo(CUSTOMER_ID.toString());
        assertThat(block.reason()).isEqualTo("Suspected fraud");
        assertThat(block.occurredAt()).isEqualTo(NOW);

        AuditEntry unblock = entries.get(1);
        assertThat(unblock.actor()).isEqualTo("admin");
        assertThat(unblock.actorRole()).isEqualTo("ADMIN");
        assertThat(unblock.action()).isEqualTo("CUSTOMER_UNBLOCKED");
        assertThat(unblock.reason()).isEqualTo("Cleared after review");
    }

    @Test
    void blankOrMissingReasonIs400ValidationFailedWithoutAuditOrChange() throws Exception {
        mockMvc.perform(blockRequest("support", CUSTOMER_ID, "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(
                        post("/api/v1/support/customers/" + CUSTOMER_ID + "/unblock")
                                .with(httpBasic("support", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(customerRepository, never()).updateBlockedUntil(any(), nullable(Instant.class));
        assertThat(fakeAuditService.entries()).isEmpty();
    }

    @Test
    void unknownCustomerIs404CustomerNotFound() throws Exception {
        mockMvc.perform(blockRequest("support", UNKNOWN_ID, "Suspected fraud"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));

        mockMvc.perform(unblockRequest("support", UNKNOWN_ID, "Cleared after review"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
        assertThat(fakeAuditService.entries()).isEmpty();
    }

    @Test
    void customerAndAgentAreForbiddenAndUnauthenticatedIs401() throws Exception {
        for (String forbiddenUser : List.of("customer", "agent")) {
            mockMvc.perform(blockRequest(forbiddenUser, CUSTOMER_ID, "Suspected fraud"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mockMvc.perform(unblockRequest(forbiddenUser, CUSTOMER_ID, "Cleared after review"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        mockMvc.perform(
                        post("/api/v1/support/customers/" + CUSTOMER_ID + "/block")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Suspected fraud\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        verify(customerRepository, never()).updateBlockedUntil(any(), nullable(Instant.class));
        assertThat(fakeAuditService.entries()).isEmpty();
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            blockRequest(String username, UUID customerId, String reason) {
        return post("/api/v1/support/customers/" + customerId + "/block")
                .with(httpBasic(username, "demo"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"" + reason + "\"}");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
            unblockRequest(String username, UUID customerId, String reason) {
        return post("/api/v1/support/customers/" + customerId + "/unblock")
                .with(httpBasic(username, "demo"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"" + reason + "\"}");
    }
}
