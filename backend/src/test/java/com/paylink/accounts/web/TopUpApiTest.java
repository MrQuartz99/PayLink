package com.paylink.accounts.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.WalletService;
import com.paylink.audit.MoneyMoved;
import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** FR-4 top-up endpoint: crediting, idempotency, declines, range, blocked, validation. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class TopUpApiTest {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired private MockMvc mockMvc;
    @Autowired private WalletService walletService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ApplicationEvents applicationEvents;

    /** A freshly registered customer (own wallet at 0.00) so tests never share balances. */
    private record Customer(String phone, String customerId, String walletId) {}

    private Customer registerCustomer() throws Exception {
        String phone = String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String response =
                mockMvc.perform(
                                post("/api/v1/customers")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"fullName\":\"Top Up User\",\"phone\":\""
                                                        + phone
                                                        + "\",\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + PASSWORD
                                                        + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return new Customer(
                phone, extractUuid(response, "customerId"), extractUuid(response, "walletId"));
    }

    private MockHttpServletRequestBuilder topUpRequest(
            Customer customer, String key, String amount) {
        var request =
                post("/api/v1/wallets/me/top-ups")
                        .with(httpBasic(customer.phone(), PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"" + amount + "\"}");
        return key == null ? request : request.header("Idempotency-Key", key);
    }

    private Integer topUpLedgerCount(String walletId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM accounts.ledger_entry WHERE wallet_id = ? AND type = 'TOP_UP'",
                Integer.class,
                UUID.fromString(walletId));
    }

    @Test
    void topUpCreditsOncePublishesOneEventAndReturnsSummary() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "key-credit-1", "500.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.walletId").value(customer.walletId()))
                .andExpect(jsonPath("$.available").value("500.00"))
                .andExpect(jsonPath("$.held").value("0.00"))
                .andExpect(jsonPath("$.currency").value("EGP"))
                .andExpect(jsonPath("$.verificationLevel").value("BASIC"));

        assertThat(topUpLedgerCount(customer.walletId())).isEqualTo(1);
        assertThat(walletService.balanceOf(UUID.fromString(customer.walletId())).available())
                .isEqualTo(Money.of("500.00"));
        List<MoneyMoved> events =
                applicationEvents.stream(MoneyMoved.class)
                        .filter(
                                event ->
                                        event.walletId()
                                                .equals(UUID.fromString(customer.walletId())))
                        .filter(event -> event.entryType().equals("TOP_UP"))
                        .toList();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).amount()).isEqualTo(Money.of("500.00"));
    }

    @Test
    void sameKeySameAmountReplaysWithoutSecondCredit() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "key-replay-1", "500.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value("500.00"));
        mockMvc.perform(topUpRequest(customer, "key-replay-1", "500.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.available").value("500.00"));

        assertThat(topUpLedgerCount(customer.walletId())).isEqualTo(1);
    }

    @Test
    void sameKeyDifferentAmountIs409() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "key-reused-1", "500.00"))
                .andExpect(status().isCreated());
        mockMvc.perform(topUpRequest(customer, "key-reused-1", "600.00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));

        assertThat(topUpLedgerCount(customer.walletId())).isEqualTo(1);
        assertThat(walletService.balanceOf(UUID.fromString(customer.walletId())).available())
                .isEqualTo(Money.of("500.00"));
    }

    @Test
    void missingOrBlankIdempotencyKeyIs400() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, null, "500.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        mockMvc.perform(topUpRequest(customer, "   ", "500.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        assertThat(topUpLedgerCount(customer.walletId())).isZero();
    }

    @Test
    void tooLongIdempotencyKeyIs400ValidationFailed() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "k".repeat(65), "500.00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(topUpLedgerCount(customer.walletId())).isZero();
    }

    @Test
    void declinedAmountIs422AndStoresNothing() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "key-declined-1", "13.13"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TOP_UP_DECLINED"));

        assertThat(topUpLedgerCount(customer.walletId())).isZero();
        assertThat(walletService.balanceOf(UUID.fromString(customer.walletId())).available())
                .isEqualTo(Money.zero());
    }

    @Test
    void outOfRangeAmountsAre422() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "key-range-low", "9.99"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TOP_UP_OUT_OF_RANGE"));
        mockMvc.perform(topUpRequest(customer, "key-range-high", "30000.01"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TOP_UP_OUT_OF_RANGE"));
        assertThat(topUpLedgerCount(customer.walletId())).isZero();
    }

    @Test
    void blockedCustomerIs422() throws Exception {
        Customer customer = registerCustomer();
        jdbcTemplate.update(
                "UPDATE accounts.customer SET blocked_until = now() + interval '1 day' WHERE id = ?",
                UUID.fromString(customer.customerId()));

        mockMvc.perform(topUpRequest(customer, "key-blocked-1", "500.00"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));
        assertThat(topUpLedgerCount(customer.walletId())).isZero();
    }

    @Test
    void amountWithThreeDecimalsIs400() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(topUpRequest(customer, "key-format-1", "1.234"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(topUpLedgerCount(customer.walletId())).isZero();
    }

    private String extractUuid(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker) + marker.length();
        return json.substring(start, json.indexOf('"', start));
    }
}
