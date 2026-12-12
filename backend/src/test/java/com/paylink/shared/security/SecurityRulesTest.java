package com.paylink.shared.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest({MeController.class, SecurityRulesTest.StubRoleEndpoints.class})
@Import({SecurityConfig.class, SecurityRulesTest.StubRoleEndpoints.class})
class SecurityRulesTest {

    @Autowired private MockMvc mockMvc;

    // Users now come from the database (AccountUserDetailsService), which a @WebMvcTest slice
    // does not load. Stub the two demo logins this test exercises; assertions are unchanged.
    @MockitoBean private UserDetailsService userDetailsService;

    @BeforeEach
    void stubDemoLogins() {
        String demoHash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("demo");
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("customer"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000001"),
                                "customer",
                                demoHash,
                                "CUSTOMER",
                                "Nadia Hassan"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("admin"))
                .thenReturn(
                        new PayLinkUser(
                                UUID.fromString("33333333-0000-4000-8000-000000000004"),
                                "admin",
                                demoHash,
                                "ADMIN",
                                "Tarek Mansour"));
    }

    @Test
    void returns401ProblemDetailWithoutWwwAuthenticateHeader() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void returns200AndCurrentUserForAuthenticatedCustomer() throws Exception {
        mockMvc.perform(get("/api/v1/me").with(httpBasic("customer", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("customer"))
                .andExpect(jsonPath("$.displayName").value("Nadia Hassan"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.subjectId").value("33333333-0000-4000-8000-000000000001"));
    }

    @Test
    void rejectsCustomerFromAdminAndSupportEndpointsWith403ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/admin/x").with(httpBasic("customer", "demo")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/support/x").with(httpBasic("customer", "demo")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void allowsAdminOnAdminAndSupportEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/admin/x").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/support/x").with(httpBasic("admin", "demo")))
                .andExpect(status().isOk());
    }

    @RestController
    static class StubRoleEndpoints {

        @GetMapping("/api/v1/admin/x")
        String adminOnly() {
            return "ok";
        }

        @GetMapping("/api/v1/support/x")
        String supportOrAdmin() {
            return "ok";
        }
    }
}
