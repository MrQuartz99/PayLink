package com.paylink.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.WalletOpening;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.audit.MoneyMoved;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * Runs the {@link WalletService} contract against the real JPA service, plus checks only the real
 * service can prove: events, the append-only triggers, ledger-sum balances, and the seeded PayLink
 * fees wallet. Every test opens fresh owners, so no cleanup is needed.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class WalletApplicationServiceContractTest extends WalletServiceContract {

    /** Fixed ids seeded by V2 (plan D8); Member B credits this wallet with FEE_INCOME. */
    private static final UUID FEES_OWNER_ID =
            UUID.fromString("00000000-0000-4000-8000-0000000000fe");

    private static final UUID FEES_WALLET_ID =
            UUID.fromString("00000000-0000-4000-8000-0000000000ff");

    @Autowired private WalletService walletService;
    @Autowired private WalletOpening walletOpening;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationEvents applicationEvents;

    @Override
    protected WalletService service() {
        return walletService;
    }

    @Override
    protected UUID openWalletWith(UUID ownerId, Money initialAvailable) {
        UUID walletId = walletOpening.open(ownerId, WalletOwnerType.CUSTOMER);
        if (!initialAvailable.isZero()) {
            walletService.credit(walletId, initialAvailable, LedgerEntryType.TOP_UP, "OPENING");
        }
        return walletId;
    }

    @Test
    void feesWalletIsSeededWithFixedIds() {
        assertThat(walletService.walletIdOf(FEES_OWNER_ID)).isEqualTo(FEES_WALLET_ID);
        assertThat(walletService.balanceOf(FEES_WALLET_ID).available()).isEqualTo(Money.zero());
    }

    @Test
    void eachOperationPublishesExactlyOneMoneyMovedEvent() {
        UUID walletId = openWalletWith(UUID.randomUUID(), Money.of("500.00"));
        UUID holdId = walletService.hold(walletId, Money.of("352.50"), "PAY-EVENTS");
        walletService.capture(holdId);
        walletService.capture(holdId); // no-op retry: must not publish a second CAPTURE event

        List<MoneyMoved> events =
                applicationEvents.stream(MoneyMoved.class)
                        .filter(event -> event.walletId().equals(walletId))
                        .toList();

        assertThat(events).hasSize(3);
        assertThat(events)
                .extracting(MoneyMoved::entryType)
                .containsExactly("TOP_UP", "HOLD", "CAPTURE");
        assertThat(events)
                .extracting(MoneyMoved::amount)
                .containsExactly(Money.of("500.00"), Money.of("352.50"), Money.of("352.50"));
        assertThat(events).allSatisfy(event -> assertThat(event.actor()).isEqualTo("system"));
        assertThat(events).allSatisfy(event -> assertThat(event.amount().isNegative()).isFalse());
    }

    @Test
    void ledgerEntriesCannotBeUpdatedOrDeleted() {
        UUID walletId = openWalletWith(UUID.randomUUID(), Money.of("10.00"));
        UUID entryId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM accounts.ledger_entry WHERE wallet_id = ?",
                        UUID.class,
                        walletId);

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "UPDATE accounts.ledger_entry SET reference = 'x' WHERE id = ?",
                                        entryId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM accounts.ledger_entry WHERE id = ?", entryId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void databaseRefusesASecondFinalEntryForTheSameHold() {
        UUID walletId = openWalletWith(UUID.randomUUID(), Money.of("500.00"));
        UUID holdId = walletService.hold(walletId, Money.of("100.00"), "PAY-FINAL-INDEX");
        walletService.capture(holdId);

        // Even bypassing the service, the database refuses a HOLD_RELEASE after CAPTURE:
        // unique index uq_ledger_entry_hold_final in V4 (capture-vs-release race guard).
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "INSERT INTO accounts.ledger_entry"
                                                + " (id, wallet_id, type, available_delta, held_delta, reference, hold_id)"
                                                + " VALUES (?, ?, 'HOLD_RELEASE', 100.00, -100.00, 'PAY-FINAL-INDEX', ?)",
                                        UUID.randomUUID(),
                                        walletId,
                                        holdId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void auditLogRowsCannotBeUpdatedOrDeleted() {
        UUID auditId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO audit.audit_log"
                        + " (id, actor, actor_role, action, entity_type, entity_id, amount, reason, occurred_at)"
                        + " VALUES (?, 'system', 'SYSTEM', 'TEST', 'Wallet', ?, 10.00, 'append-only check', ?)",
                auditId,
                UUID.randomUUID().toString(),
                Timestamp.from(Instant.now()));

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "UPDATE audit.audit_log SET reason = 'x' WHERE id = ?",
                                        auditId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "DELETE FROM audit.audit_log WHERE id = ?", auditId))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void balanceEqualsTheLedgerSums() {
        UUID walletId = openWalletWith(UUID.randomUUID(), Money.of("500.00"));
        UUID captured = walletService.hold(walletId, Money.of("352.50"), "PAY-LEDGER-1");
        walletService.capture(captured);
        UUID released = walletService.hold(walletId, Money.of("50.00"), "PAY-LEDGER-2");
        walletService.release(released);
        walletService.credit(walletId, Money.of("2.50"), LedgerEntryType.FEE_INCOME, "FEE-1");

        Map<String, Object> sums =
                jdbcTemplate.queryForMap(
                        "SELECT coalesce(SUM(available_delta), 0) AS available,"
                                + " coalesce(SUM(held_delta), 0) AS held"
                                + " FROM accounts.ledger_entry WHERE wallet_id = ?",
                        walletId);
        WalletBalance balance = walletService.balanceOf(walletId);

        assertThat(balance.available()).isEqualTo(Money.of((BigDecimal) sums.get("available")));
        assertThat(balance.held()).isEqualTo(Money.of((BigDecimal) sums.get("held")));
        assertThat(balance.available()).isEqualTo(Money.of("150.00"));
        assertThat(balance.held()).isEqualTo(Money.zero());
    }
}
