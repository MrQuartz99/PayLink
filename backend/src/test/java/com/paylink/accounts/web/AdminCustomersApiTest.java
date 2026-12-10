package com.paylink.accounts.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.CustomerRegistration;
import com.paylink.audit.AdminActionPerformed;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** FR-2 admin endpoints: search filters, verification audit/idempotency, role enforcement. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
class AdminCustomersApiTest {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired private MockMvc mockMvc;
    @Autowired private CustomerRegistration customerRegistration;
    @Autowired private ApplicationEvents applicationEvents;

    private record Customer(UUID id, String phone, String email) {}

    private Customer register(String fullName) {
        String phone = String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        String email = "user-" + UUID.randomUUID() + "@example.com";
        var registered = customerRegistration.register(fullName, phone, email, PASSWORD);
        return new Customer(registered.customerId(), phone, email);
    }

    private MockHttpServletRequestBuilder verifyRequest(String username, UUID customerId) {
        return post("/api/v1/admin/customers/" + customerId + "/verification")
                .with(httpBasic(username, "demo"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"KYC documents checked\"}");
    }

    private List<AdminActionPerformed> verificationEventsFor(UUID customerId) {
        return applicationEvents.stream(AdminActionPerformed.class)
                .filter(event -> event.entityId().equals(customerId.toString()))
                .toList();
    }

    @Test
    void listMatchesNamePhoneAndEmailCaseInsensitivelyNewestFirst() throws Exception {
        Customer older = register("Alice Older");
        Customer newer = register("Alice Newer");

        // Name contains, case-insensitive, newest (the later registration) first.
        mockMvc.perform(get("/api/v1/admin/customers?query=alice").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].fullName").value("Alice Newer"))
                .andExpect(jsonPath("$.items[1].fullName").value("Alice Older"));

        // Phone contains isolates one customer.
        mockMvc.perform(
                        get("/api/v1/admin/customers?query=" + older.phone())
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(older.id().toString()))
                .andExpect(jsonPath("$.items[0].email").value(older.email()))
                .andExpect(jsonPath("$.items[0].level").value("BASIC"));

        // Email fragment (unique per customer) isolates the other.
        String emailFragment = newer.email().substring(5, 13);
        mockMvc.perform(
                        get("/api/v1/admin/customers?query=" + emailFragment)
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(newer.id().toString()));
    }

    @Test
    void listFiltersByLevel() throws Exception {
        Customer basic = register("Level Basic");
        Customer verified = register("Level Verified");
        mockMvc.perform(verifyRequest("admin", verified.id())).andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/admin/customers?level=VERIFIED&query=" + verified.email())
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].level").value("VERIFIED"));

        mockMvc.perform(
                        get("/api/v1/admin/customers?level=BASIC&query=" + basic.email())
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].level").value("BASIC"));
    }

    @Test
    void verifyUpgradesAndPublishesExactlyOneEvent() throws Exception {
        Customer customer = register("Verify Me");

        mockMvc.perform(verifyRequest("admin", customer.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.id().toString()))
                .andExpect(jsonPath("$.level").value("VERIFIED"));

        List<AdminActionPerformed> events = verificationEventsFor(customer.id());
        assertThat(events).hasSize(1);
        assertThat(events.get(0).action()).isEqualTo("CUSTOMER_VERIFIED");
        assertThat(events.get(0).actor()).isEqualTo("admin");
        assertThat(events.get(0).actorRole()).isEqualTo("ADMIN");
        assertThat(events.get(0).reason()).isEqualTo("KYC documents checked");
    }

    @Test
    void verifyAgainIsIdempotentWithNoSecondEvent() throws Exception {
        Customer customer = register("Verify Twice");
        mockMvc.perform(verifyRequest("admin", customer.id())).andExpect(status().isOk());

        mockMvc.perform(verifyRequest("support", customer.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.level").value("VERIFIED"));

        assertThat(verificationEventsFor(customer.id())).hasSize(1);
    }

    @Test
    void verifyUnknownCustomerIs404() throws Exception {
        mockMvc.perform(verifyRequest("admin", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
    }

    @Test
    void blankOrShortReasonIs400() throws Exception {
        Customer customer = register("Reason Check");

        mockMvc.perform(
                        post("/api/v1/admin/customers/" + customer.id() + "/verification")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(
                        post("/api/v1/admin/customers/" + customer.id() + "/verification")
                                .with(httpBasic("admin", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"ab\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void supportCanListAndVerify() throws Exception {
        Customer customer = register("Support Handled");

        mockMvc.perform(
                        get("/api/v1/admin/customers?query=" + customer.email())
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk());
        mockMvc.perform(verifyRequest("support", customer.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.level").value("VERIFIED"));
        assertThat(verificationEventsFor(customer.id()).get(0).actorRole()).isEqualTo("SUPPORT");
    }

    @Test
    void customerAndAgentAreForbiddenOnBothEndpoints() throws Exception {
        Customer customer = register("Forbidden Actor");
        Customer target = register("Forbidden Target");

        // The registered customer authenticates with phone + password.
        mockMvc.perform(get("/api/v1/admin/customers").with(httpBasic(customer.phone(), PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(
                        post("/api/v1/admin/customers/" + target.id() + "/verification")
                                .with(httpBasic(customer.phone(), PASSWORD))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"KYC documents checked\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/customers").with(httpBasic("agent", "demo")))
                .andExpect(status().isForbidden());
        mockMvc.perform(verifyRequest("agent", target.id())).andExpect(status().isForbidden());
    }
}
