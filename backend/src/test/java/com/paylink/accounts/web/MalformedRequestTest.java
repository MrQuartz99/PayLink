package com.paylink.accounts.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Regression tests for malformed requests against the real accounts endpoints (#31 review):
 * Spring's own errors (bad parameter type, wrong content type, unknown route, wrong method) must
 * keep their 4xx status instead of being flattened to 500 by the shared catch-all.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MalformedRequestTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void nonNumericLedgerPageIs400() throws Exception {
        mockMvc.perform(
                        get("/api/v1/wallets/me/ledger?page=abc")
                                .with(httpBasic("customer", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void nonNumericAdminSizeIs400() throws Exception {
        mockMvc.perform(get("/api/v1/admin/customers?size=xyz").with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void topUpAsTextPlainIs415() throws Exception {
        mockMvc.perform(
                        post("/api/v1/wallets/me/top-ups")
                                .with(httpBasic("customer", "demo"))
                                .header("Idempotency-Key", "malformed-1")
                                .contentType(MediaType.TEXT_PLAIN)
                                .content("500.00"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void unknownRouteIs404() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist").with(httpBasic("customer", "demo")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void deleteOnWalletSummaryIs405() throws Exception {
        mockMvc.perform(delete("/api/v1/wallets/me").with(httpBasic("customer", "demo")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}
