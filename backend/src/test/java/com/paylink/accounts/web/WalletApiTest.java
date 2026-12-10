package com.paylink.accounts.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletService;
import com.paylink.shared.Money;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** FR-3 wallet summary + ledger history: values, ordering, filter, paging, roles. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WalletApiTest {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired private MockMvc mockMvc;
    @Autowired private WalletService walletService;

    private record Customer(String phone, UUID walletId) {}

    private Customer registerCustomer() throws Exception {
        String phone = String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String response =
                mockMvc.perform(
                                post("/api/v1/customers")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"fullName\":\"Wallet User\",\"phone\":\""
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
        return new Customer(phone, UUID.fromString(extractUuid(response, "walletId")));
    }

    @Test
    void summaryShowsAvailableHeldAndLevel() throws Exception {
        Customer customer = registerCustomer();
        walletService.credit(
                customer.walletId(), Money.of("500.00"), LedgerEntryType.TOP_UP, "TOP-UP-1");
        walletService.hold(customer.walletId(), Money.of("352.50"), "PAY-1");

        mockMvc.perform(get("/api/v1/wallets/me").with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value(customer.walletId().toString()))
                .andExpect(jsonPath("$.available").value("147.50"))
                .andExpect(jsonPath("$.held").value("352.50"))
                .andExpect(jsonPath("$.currency").value("EGP"))
                .andExpect(jsonPath("$.verificationLevel").value("BASIC"));
    }

    @Test
    void ledgerIsNewestFirstWithPagingAndTotal() throws Exception {
        Customer customer = registerCustomer();
        walletService.credit(
                customer.walletId(), Money.of("500.00"), LedgerEntryType.TOP_UP, "SEQ-1");
        walletService.credit(
                customer.walletId(), Money.of("250.50"), LedgerEntryType.TOP_UP, "SEQ-2");
        UUID holdId = walletService.hold(customer.walletId(), Money.of("100.00"), "SEQ-3");

        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?page=0&size=2")
                                .with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.items[0].reference").value("SEQ-3"))
                .andExpect(jsonPath("$.items[1].reference").value("SEQ-2"));

        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?page=1&size=2")
                                .with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].reference").value("SEQ-1"));

        walletService.capture(holdId); // keep the wallet tidy for any later assertion reuse
    }

    @Test
    void ledgerSignedDirectionsAndPositiveAmounts() throws Exception {
        Customer customer = registerCustomer();
        walletService.credit(
                customer.walletId(), Money.of("500.00"), LedgerEntryType.TOP_UP, "DIR-TOPUP");
        UUID capturedHold = walletService.hold(customer.walletId(), Money.of("100.00"), "DIR-HOLD");
        walletService.capture(capturedHold);
        UUID releasedHold =
                walletService.hold(customer.walletId(), Money.of("50.00"), "DIR-HOLD-2");
        walletService.release(releasedHold);

        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?size=100")
                                .with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.type=='TOP_UP')].amount").value("500.00"))
                .andExpect(jsonPath("$.items[?(@.type=='TOP_UP')].signedDirection").value("+"))
                .andExpect(
                        jsonPath("$.items[?(@.type=='HOLD')].amount")
                                .value(org.hamcrest.Matchers.containsInAnyOrder("100.00", "50.00")))
                .andExpect(
                        jsonPath("$.items[?(@.type=='HOLD')].signedDirection")
                                .value(
                                        org.hamcrest.Matchers.everyItem(
                                                org.hamcrest.Matchers.is("-"))))
                .andExpect(jsonPath("$.items[?(@.type=='CAPTURE')].amount").value("100.00"))
                .andExpect(jsonPath("$.items[?(@.type=='CAPTURE')].signedDirection").value("-"))
                .andExpect(jsonPath("$.items[?(@.type=='HOLD_RELEASE')].amount").value("50.00"))
                .andExpect(
                        jsonPath("$.items[?(@.type=='HOLD_RELEASE')].signedDirection").value("+"));
    }

    @Test
    void ledgerTypeFilterAndBadType() throws Exception {
        Customer customer = registerCustomer();
        walletService.credit(
                customer.walletId(), Money.of("500.00"), LedgerEntryType.TOP_UP, "FILTER-1");
        walletService.hold(customer.walletId(), Money.of("100.00"), "FILTER-2");

        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?type=HOLD")
                                .with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("HOLD"))
                .andExpect(jsonPath("$.items[0].reference").value("FILTER-2"));

        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?type=NOPE")
                                .with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void negativePageIs400() throws Exception {
        Customer customer = registerCustomer();

        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?page=-1")
                                .with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void agentAndAdminCannotUseCustomerWalletEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/wallets/me").with(httpBasic("agent", "demo")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/wallets/me").with(httpBasic("admin", "demo")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/wallets/me/ledger").with(httpBasic("agent", "demo")))
                .andExpect(status().isForbidden());
    }

    private String extractUuid(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker) + marker.length();
        return json.substring(start, json.indexOf('"', start));
    }
}
