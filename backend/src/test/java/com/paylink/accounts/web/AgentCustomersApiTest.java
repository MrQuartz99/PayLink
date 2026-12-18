package com.paylink.accounts.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import com.paylink.accounts.application.CustomerRegistration;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * FR-17 agent lookup (issue #90): an agent at a shop knows the customer's phone, not their id, so
 * the agent pay screen resolves the phone before the inquiry.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AgentCustomersApiTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CustomerRegistration customerRegistration;

    @Test
    void agentFindsCustomerByPhone() throws Exception {
        String phone = String.format("011%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        UUID id =
                customerRegistration
                        .register(
                                "Karim Agentlookup",
                                phone,
                                "user-" + UUID.randomUUID() + "@example.com",
                                "correct-horse-1")
                        .customerId();

        mockMvc.perform(
                        get("/api/v1/agent/customers")
                                .param("phone", " " + phone + " ")
                                .with(httpBasic("agent", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.fullName").value("Karim Agentlookup"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void unknownPhoneIsNotFound() throws Exception {
        mockMvc.perform(
                        get("/api/v1/agent/customers")
                                .param("phone", "01299999999")
                                .with(httpBasic("agent", "demo")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
    }

    @Test
    void onlyAgentsCanLookUpCustomers() throws Exception {
        mockMvc.perform(
                        get("/api/v1/agent/customers")
                                .param("phone", "01000000001")
                                .with(httpBasic("customer", "demo")))
                .andExpect(status().isForbidden());
    }
}
