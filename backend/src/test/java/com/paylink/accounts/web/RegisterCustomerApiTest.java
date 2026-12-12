package com.paylink.accounts.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** FR-1 registration endpoint: happy path, duplicates, validation, login with the phone. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RegisterCustomerApiTest {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired private MockMvc mockMvc;
    @Autowired private WalletService walletService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void registersCustomerWithBasicLevelAndZeroWallet() throws Exception {
        String phone = randomPhone();
        String email = randomEmail();

        String response =
                mockMvc.perform(postJson(phone, email, "Nadia Hassan"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.level").value("BASIC"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        UUID walletId = extractUuid(response, "walletId");
        assertThat(walletService.balanceOf(walletId).available()).isEqualTo(Money.zero());
        assertThat(walletService.balanceOf(walletId).held()).isEqualTo(Money.zero());

        // The password is stored BCrypt-hashed under the phone username, never in plain text.
        String storedHash =
                jdbcTemplate.queryForObject(
                        "SELECT password_hash FROM accounts.user_account WHERE username = ?",
                        String.class,
                        phone);
        assertThat(storedHash).startsWith("{bcrypt}$2");
        assertThat(storedHash).isNotEqualTo(PASSWORD);

        // And the new customer can sign in with phone + password.
        String customerId = extractUuid(response, "customerId").toString();
        mockMvc.perform(get("/api/v1/me").with(httpBasic(phone, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(phone))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.subjectId").value(customerId));
    }

    @Test
    void duplicatePhoneIs409() throws Exception {
        String phone = randomPhone();
        mockMvc.perform(postJson(phone, randomEmail(), "First User"))
                .andExpect(status().isCreated());

        mockMvc.perform(postJson(phone, randomEmail(), "Second User"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PHONE"));
    }

    @Test
    void duplicateEmailIs409EvenWithDifferentCase() throws Exception {
        String email = randomEmail();
        mockMvc.perform(postJson(randomPhone(), email, "First User"))
                .andExpect(status().isCreated());

        mockMvc.perform(postJson(randomPhone(), email.toUpperCase(), "Second User"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    void invalidFieldsAre400WithErrorsPerField() throws Exception {
        mockMvc.perform(
                        post("/api/v1/customers")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"fullName\":\"ab\",\"phone\":\"123\","
                                                + "\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasSize(4)))
                .andExpect(
                        jsonPath("$.errors[*].field")
                                .value(
                                        containsInAnyOrder(
                                                "fullName", "phone", "email", "password")));
    }

    private MockHttpServletRequestBuilder postJson(String phone, String email, String fullName) {
        return post("/api/v1/customers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                        "{\"fullName\":\""
                                + fullName
                                + "\",\"phone\":\""
                                + phone
                                + "\",\"email\":\""
                                + email
                                + "\",\"password\":\""
                                + PASSWORD
                                + "\"}");
    }

    private String randomPhone() {
        return String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private String randomEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private UUID extractUuid(String json, String field) {
        String marker = "\"" + field + "\":\"";
        int start = json.indexOf(marker) + marker.length();
        return UUID.fromString(json.substring(start, json.indexOf('"', start)));
    }
}
