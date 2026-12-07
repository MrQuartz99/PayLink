package com.paylink.catalog.web;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.catalog.BillerCategory;
import com.paylink.catalog.BillerInfo;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.InputFieldInfo;
import com.paylink.catalog.ServiceInfo;
import com.paylink.shared.Money;
import com.paylink.shared.security.SecurityConfig;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BillerController.class)
@Import(SecurityConfig.class)
class BillerControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CatalogService catalogService;

    @Test
    void returnsBillersWithMoneyAsStringForAuthenticatedUser() throws Exception {
        UUID billerId = UUID.fromString("11111111-0000-4000-8000-000000000001");
        UUID serviceId = UUID.fromString("22222222-0000-4000-8000-000000000001");
        when(catalogService.activeBillers())
                .thenReturn(
                        List.of(
                                new BillerInfo(
                                        billerId,
                                        "ELECTROCO",
                                        "ElectroCo",
                                        BillerCategory.ELECTRICITY,
                                        List.of(
                                                new ServiceInfo(
                                                        serviceId,
                                                        billerId,
                                                        "ELECTROCO",
                                                        "ELECTRICITY_BILL",
                                                        "Electricity Bill",
                                                        Money.of("5.00"),
                                                        Money.of("10000.00"),
                                                        true,
                                                        true,
                                                        List.of(
                                                                new InputFieldInfo(
                                                                        "meter_number",
                                                                        "Meter Number",
                                                                        "^[0-9]{11}$",
                                                                        true)))))));

        mockMvc.perform(get("/api/v1/billers").with(httpBasic("customer", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.items[0].code").value("ELECTROCO"))
                .andExpect(jsonPath("$.items[0].services[0].minAmount").value("5.00"))
                .andExpect(jsonPath("$.items[0].services[0].maxAmount").value("10000.00"))
                .andExpect(
                        jsonPath("$.items[0].services[0].inputFields[0].name")
                                .value("meter_number"));
    }

    @Test
    void rejectsAnonymousRequestWith401() throws Exception {
        mockMvc.perform(get("/api/v1/billers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
