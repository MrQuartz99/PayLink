package com.paylink.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletService;
import com.paylink.accounts.application.CustomerRegistration;
import com.paylink.accounts.application.WalletOpening;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.audit.application.AuditWriter;
import com.paylink.audit.persistence.AuditLogRepository;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.Repository;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Proves the synchronous audit listener (plan F2 to F4): every ledger movement and the #31
 * verification admin action produces exactly one audit row in the same transaction, and a failed
 * audit insert rolls the money movement back. Fresh wallet/customer per test, so shared-database
 * rows from other tests never leak into the counts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuditEventListenerTest {

    @Autowired private WalletService walletService;
    @Autowired private WalletOpening walletOpening;
    @Autowired private CustomerRegistration customerRegistration;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MockMvc mockMvc;

    // The listener writes through this bean; spying on it simulates a failing audit insert.
    @MockitoSpyBean private AuditWriter auditWriter;

    private UUID openWalletWith(String initialAvailable) {
        UUID walletId = walletOpening.open(UUID.randomUUID(), WalletOwnerType.CUSTOMER);
        walletService.credit(
                walletId, Money.of(initialAvailable), LedgerEntryType.TOP_UP, "OPENING");
        return walletId;
    }

    private List<Map<String, Object>> auditRowsForWallet(UUID walletId) {
        return jdbcTemplate.queryForList(
                "SELECT actor, actor_role, action, entity_type, entity_id, amount, reason"
                        + " FROM audit.audit_log WHERE entity_type = 'WALLET' AND entity_id = ?"
                        + " ORDER BY occurred_at ASC, action ASC",
                walletId.toString());
    }

    private long ledgerRowsForWallet(UUID walletId) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM accounts.ledger_entry WHERE wallet_id = ?",
                        Long.class,
                        walletId);
        return count != null ? count : 0;
    }

    @Test
    void everyMoneyMovementProducesExactlyOneAuditRow() {
        UUID walletId = openWalletWith("500.00"); // TOP_UP 500.00
        UUID capturedHold = walletService.hold(walletId, Money.of("100.00"), "PAY-A");
        UUID releasedHold = walletService.hold(walletId, Money.of("50.00"), "PAY-B");
        walletService.capture(capturedHold);
        walletService.release(releasedHold);
        // One hold cannot be both captured and released: this adds no ledger or audit row.
        assertThatThrownBy(() -> walletService.capture(releasedHold))
                .isInstanceOfSatisfying(
                        com.paylink.shared.ConflictException.class,
                        e -> assertThat(e.code()).isEqualTo("HOLD_ALREADY_FINAL"));

        List<Map<String, Object>> rows = auditRowsForWallet(walletId);

        assertThat(rows).hasSize(5);
        assertThat(rows.size()).isEqualTo(ledgerRowsForWallet(walletId));
        assertThat(rows)
                .extracting(row -> row.get("action"))
                .containsExactlyInAnyOrder(
                        "MONEY_TOP_UP",
                        "MONEY_HOLD",
                        "MONEY_HOLD",
                        "MONEY_CAPTURE",
                        "MONEY_HOLD_RELEASE");
        assertThat(rows)
                .extracting(row -> new BigDecimal(row.get("amount").toString()))
                .containsExactlyInAnyOrder(
                        new BigDecimal("500.00"),
                        new BigDecimal("100.00"),
                        new BigDecimal("50.00"),
                        new BigDecimal("100.00"),
                        new BigDecimal("50.00"));
        // Service calls here run without a security context: actor system, role SYSTEM (plan F3).
        assertThat(rows)
                .allSatisfy(
                        row -> {
                            assertThat(row.get("actor")).isEqualTo("system");
                            assertThat(row.get("actor_role")).isEqualTo("SYSTEM");
                            assertThat(row.get("entity_type")).isEqualTo("WALLET");
                            assertThat(row.get("entity_id")).isEqualTo(walletId.toString());
                        });
    }

    @Test
    void verifyingCustomerThroughEndpointProducesOneCustomerVerifiedAuditRow() throws Exception {
        String phone =
                String.format(
                        "010%08d",
                        java.util.concurrent.ThreadLocalRandom.current().nextInt(100_000_000));
        String email = "audit-" + UUID.randomUUID() + "@example.com";
        UUID customerId =
                customerRegistration
                        .register("Audit Verify", phone, email, "correct-horse-1")
                        .customerId();

        mockMvc.perform(
                        post("/api/v1/admin/customers/" + customerId + "/verification")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"KYC documents checked\"}"))
                .andExpect(status().isOk());

        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList(
                        "SELECT actor, actor_role, action, entity_type, entity_id, amount, reason"
                                + " FROM audit.audit_log"
                                + " WHERE action = 'CUSTOMER_VERIFIED' AND entity_id = ?",
                        customerId.toString());

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("actor")).isEqualTo("admin");
        assertThat(rows.get(0).get("actor_role")).isEqualTo("ADMIN");
        assertThat(rows.get(0).get("entity_type")).isEqualTo("CUSTOMER");
        assertThat(rows.get(0).get("amount")).isNull();
        assertThat(rows.get(0).get("reason")).isEqualTo("KYC documents checked");
    }

    @Test
    void failedAuditInsertRollsBackTheLedgerEntry() {
        UUID walletId = openWalletWith("100.00");
        long ledgerBefore = ledgerRowsForWallet(walletId);
        long auditBefore = auditRowsForWallet(walletId).size();

        Mockito.doThrow(new IllegalStateException("audit write failed"))
                .when(auditWriter)
                .write(any(), any());
        try {
            assertThatThrownBy(
                            () ->
                                    walletService.credit(
                                            walletId,
                                            Money.of("10.00"),
                                            LedgerEntryType.TOP_UP,
                                            "ROLLBACK"))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            Mockito.doCallRealMethod().when(auditWriter).write(any(), any());
        }

        // Same-transaction listener (plan F2): no ledger row without its audit row, ever.
        assertThat(ledgerRowsForWallet(walletId)).isEqualTo(ledgerBefore);
        assertThat(auditRowsForWallet(walletId)).hasSize((int) auditBefore);
        assertThat(walletService.balanceOf(walletId).available()).isEqualTo(Money.of("100.00"));
    }

    @Test
    void auditRepositoryExposesNoSaveUpdateOrDeleteMethod() {
        assertThat(Repository.class.isAssignableFrom(AuditLogRepository.class)).isTrue();
        assertThat(CrudRepository.class.isAssignableFrom(AuditLogRepository.class)).isFalse();
        assertThat(JpaRepository.class.isAssignableFrom(AuditLogRepository.class)).isFalse();
        assertThat(
                        Arrays.stream(AuditLogRepository.class.getMethods())
                                .map(java.lang.reflect.Method::getName)
                                .toList())
                .noneMatch(
                        name ->
                                name.startsWith("save")
                                        || name.startsWith("update")
                                        || name.startsWith("delete")
                                        || name.startsWith("remove"));
    }

    @Test
    void auditWriterExposesNoUpdateOrDeleteMethod() {
        assertThat(
                        Arrays.stream(AuditWriter.class.getDeclaredMethods())
                                .map(java.lang.reflect.Method::getName)
                                .toList())
                .noneMatch(name -> name.startsWith("update") || name.startsWith("delete"));
    }
}
