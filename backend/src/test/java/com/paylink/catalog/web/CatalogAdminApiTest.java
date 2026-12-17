package com.paylink.catalog.web;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.paylink.TestcontainersConfiguration;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * FR-6/FR-7 catalog admin endpoints over MockMvc + Testcontainers, with a WireMock ElectroCo biller
 * for the end-to-end disable proof (plan F11): the payments module already rejects disabled
 * billers/services at inquiry with 422 {@code SERVICE_DISABLED}, so these tests prove the admin
 * flags flow through {@code CatalogService.getService} unchanged.
 *
 * <p>Created billers use unique codes/names because the database is shared between tests, and the
 * seeded ElectroCo is always re-enabled afterwards ({@link #restoreSeededCatalog()}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CatalogAdminApiTest {

    private static final String ELECTROCO_ID = "11111111-0000-4000-8000-000000000001";
    private static final String ELECTRICITY_SERVICE_ID = "22222222-0000-4000-8000-000000000001";

    private static final WireMockServer ELECTROCO_SERVER = startWireMock();

    private static WireMockServer startWireMock() {
        WireMockServer server =
                new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        return server;
    }

    @AfterAll
    static void stopWireMock() {
        ELECTROCO_SERVER.stop();
    }

    @DynamicPropertySource
    static void overrideBillerUrl(DynamicPropertyRegistry registry) {
        registry.add("paylink.integration.billers.electroco.base-url", ELECTROCO_SERVER::baseUrl);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void resetStubs() {
        ELECTROCO_SERVER.resetAll();
        ELECTROCO_SERVER.stubFor(
                com.github.tomakehurst.wiremock.client.WireMock.post(
                                urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"biller_reference":"ELC-INQ-1","customer_name":"Omar Adel","amount_due_piasters":"35000"}
                                                """)));
    }

    /**
     * The seeded ElectroCo is shared with other tests: never leave it (or its service) disabled.
     */
    @AfterEach
    void restoreSeededCatalog() throws Exception {
        JsonNode detail = getBillerDetail(UUID.fromString(ELECTROCO_ID));
        if (!detail.get("active").asBoolean()) {
            patchBiller(ELECTROCO_ID, "{\"active\":true,\"reason\":\"restore after test\"}")
                    .andExpect(status().isOk());
        }
        for (JsonNode service : detail.get("services")) {
            if (!service.get("active").asBoolean()) {
                patchService(
                                ELECTROCO_ID,
                                service.get("id").asString(),
                                "{\"active\":true,\"reason\":\"restore after test\"}")
                        .andExpect(status().isOk());
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String uniqueCode(String prefix) {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder suffix = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            suffix.append(alphabet.charAt(ThreadLocalRandom.current().nextInt(alphabet.length())));
        }
        return prefix + suffix;
    }

    private String[] registerCustomer() throws Exception {
        String phone = String.format("010%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        String password = "Password123!";
        mockMvc.perform(
                        post("/api/v1/customers")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"fullName":"Catalog Tester","phone":"%s","email":"catalog-%s@paylink.local","password":"%s"}
                                        """
                                                .formatted(phone, UUID.randomUUID(), password)))
                .andExpect(status().isCreated());
        return new String[] {phone, password};
    }

    private ResultActions patchBiller(String billerId, String json) throws Exception {
        return mockMvc.perform(
                patch("/api/v1/admin/billers/" + billerId)
                        .with(httpBasic("admin", "demo"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json));
    }

    private ResultActions patchService(String billerId, String serviceId, String json)
            throws Exception {
        return mockMvc.perform(
                patch("/api/v1/admin/billers/" + billerId + "/services/" + serviceId)
                        .with(httpBasic("admin", "demo"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json));
    }

    private ResultActions postBiller(String json) throws Exception {
        return mockMvc.perform(
                post("/api/v1/admin/billers")
                        .with(httpBasic("admin", "demo"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json));
    }

    private ResultActions postService(String billerId, String json) throws Exception {
        return mockMvc.perform(
                post("/api/v1/admin/billers/" + billerId + "/services")
                        .with(httpBasic("admin", "demo"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json));
    }

    private JsonNode createBiller(String code, String name, String category) throws Exception {
        MvcResult result =
                postBiller(
                                """
                                {"code":"%s","name":"%s","category":"%s","reason":"New partner"}
                                """
                                        .formatted(code, name, category))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode getBillerDetail(UUID billerId) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/api/v1/admin/billers/" + billerId)
                                        .with(httpBasic("admin", "demo")))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private ResultActions inquire(String phone, String password, String serviceId)
            throws Exception {
        return mockMvc.perform(
                post("/api/v1/payments/inquiries")
                        .with(httpBasic(phone, password))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"serviceId\":\""
                                        + serviceId
                                        + "\",\"inputs\":{\"meter_number\":\"12345678901\"}}"));
    }

    private long auditCount(String action, String entityId) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM audit.audit_log WHERE action = ? AND entity_id = ?",
                        Long.class,
                        action,
                        entityId);
        return count != null ? count : 0;
    }

    private JsonNode findService(JsonNode detail, String code) {
        for (JsonNode service : detail.get("services")) {
            if (service.get("code").asString().equals(code)) {
                return service;
            }
        }
        throw new AssertionError("service " + code + " not in detail " + detail);
    }

    // ------------------------------------------------------------------ tests

    @Test
    void createBillerReturns201AndDuplicateCodeIs409() throws Exception {
        String code = uniqueCode("GAS");
        JsonNode created = createBiller(code, "GasCo Test", "WATER");

        assertThat(created.get("code").asString()).isEqualTo(code);
        assertThat(created.get("name").asString()).isEqualTo("GasCo Test");
        assertThat(created.get("category").asString()).isEqualTo("WATER");
        assertThat(created.get("active").asBoolean()).isTrue();
        assertThat(created.get("services").size()).isZero();
        assertThat(created.get("updatedAt").asString()).isNotBlank();
        String billerId = created.get("id").asString();

        assertThat(auditCount("BILLER_CREATED", billerId)).isEqualTo(1);

        postBiller(
                        "{\"code\":\"%s\",\"name\":\"GasCo Again\",\"category\":\"WATER\","
                                        .formatted(code)
                                + "\"reason\":\"duplicate\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_BILLER_CODE"));

        mockMvc.perform(
                        get("/api/v1/admin/billers/" + UUID.randomUUID())
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLER_NOT_FOUND"));
    }

    @Test
    void listFiltersByQueryCategoryAndActiveAndSortsByName() throws Exception {
        String fragment = "List" + UUID.randomUUID().toString().substring(0, 8);
        JsonNode alpha = createBiller(uniqueCode("ALP"), fragment + "Alpha", "WATER");
        JsonNode zulu = createBiller(uniqueCode("ZUL"), fragment + "Zulu", "INTERNET");

        mockMvc.perform(
                        get("/api/v1/admin/billers?query=" + fragment)
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].name").value(fragment + "Alpha"))
                .andExpect(jsonPath("$.items[1].name").value(fragment + "Zulu"))
                .andExpect(jsonPath("$.items[0].servicesCount").value(0));

        mockMvc.perform(
                        get("/api/v1/admin/billers?query=" + fragment + "&category=WATER")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(alpha.get("id").asString()));

        patchBiller(zulu.get("id").asString(), "{\"active\":false,\"reason\":\"Biller outage\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(
                        get("/api/v1/admin/billers?query=" + fragment + "&active=false")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(zulu.get("id").asString()));
        mockMvc.perform(
                        get("/api/v1/admin/billers?query="
                                        + fragment.toLowerCase()
                                        + "&active=true")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(alpha.get("id").asString()));

        mockMvc.perform(get("/api/v1/admin/billers?category=FIRE").with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/v1/admin/billers?active=maybe").with(httpBasic("admin", "demo")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void updateBillerRenameAndNoOpPatchPublishesNoEvent() throws Exception {
        JsonNode created = createBiller(uniqueCode("UPD"), "Update Me", "ELECTRICITY");
        String billerId = created.get("id").asString();

        patchBiller(billerId, "{\"name\":\"Updated Name\",\"reason\":\"rebrand\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Name"))
                .andExpect(jsonPath("$.code").value(created.get("code").asString()));
        assertThat(auditCount("BILLER_UPDATED", billerId)).isEqualTo(1);

        JsonNode afterRename = getBillerDetail(UUID.fromString(billerId));
        patchBiller(
                        billerId,
                        "{\"name\":\"Updated Name\",\"category\":\"ELECTRICITY\","
                                + "\"reason\":\"no change here\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedAt").value(afterRename.get("updatedAt").asString()));
        assertThat(auditCount("BILLER_UPDATED", billerId)).isEqualTo(1);
        assertThat(auditCount("BILLER_CREATED", billerId)).isEqualTo(1);

        patchBiller(UUID.randomUUID().toString(), "{\"name\":\"Nope\",\"reason\":\"ghost\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLER_NOT_FOUND"));
    }

    @Test
    void renameAndDisableInOnePatchPublishesSingleDisableEvent() throws Exception {
        JsonNode created = createBiller(uniqueCode("DIS"), "Disable Me", "INTERNET");
        String billerId = created.get("id").asString();

        patchBiller(
                        billerId,
                        "{\"name\":\"Disabled Name\",\"active\":false,\"reason\":\"Biller outage\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Disabled Name"))
                .andExpect(jsonPath("$.active").value(false));

        assertThat(auditCount("BILLER_DISABLED", billerId)).isEqualTo(1);
        assertThat(auditCount("BILLER_UPDATED", billerId)).isZero();
    }

    @Test
    void disablingBillerBlocksNewInquiryUntilReenabled() throws Exception {
        String[] customer = registerCustomer();
        inquire(customer[0], customer[1], ELECTRICITY_SERVICE_ID).andExpect(status().isOk());

        long disabledBefore = auditCount("BILLER_DISABLED", ELECTROCO_ID);
        patchBiller(ELECTROCO_ID, "{\"active\":false,\"reason\":\"Biller outage\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        assertThat(auditCount("BILLER_DISABLED", ELECTROCO_ID)).isEqualTo(disabledBefore + 1);

        mockMvc.perform(get("/api/v1/billers").with(httpBasic(customer[0], customer[1])))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].code").value(not(hasItem("ELECTROCO"))));

        inquire(customer[0], customer[1], ELECTRICITY_SERVICE_ID)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SERVICE_DISABLED"));

        patchBiller(ELECTROCO_ID, "{\"active\":true,\"reason\":\"Biller recovered\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        inquire(customer[0], customer[1], ELECTRICITY_SERVICE_ID).andExpect(status().isOk());
    }

    @Test
    void disablingSingleServiceBlocksInquiryUntilReenabled() throws Exception {
        String[] customer = registerCustomer();

        patchService(
                        ELECTROCO_ID,
                        ELECTRICITY_SERVICE_ID,
                        "{\"active\":false,\"reason\":\"Service maintenance\"}")
                .andExpect(status().isOk());
        assertThat(auditCount("SERVICE_DISABLED", ELECTRICITY_SERVICE_ID))
                .isGreaterThanOrEqualTo(1);

        mockMvc.perform(get("/api/v1/billers").with(httpBasic(customer[0], customer[1])))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.items[?(@.code=='ELECTROCO')].services[*].code")
                                .value(not(hasItem("ELECTRICITY_BILL"))));

        inquire(customer[0], customer[1], ELECTRICITY_SERVICE_ID)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SERVICE_DISABLED"));

        patchService(
                        ELECTROCO_ID,
                        ELECTRICITY_SERVICE_ID,
                        "{\"active\":true,\"reason\":\"Service restored\"}")
                .andExpect(status().isOk());
        inquire(customer[0], customer[1], ELECTRICITY_SERVICE_ID).andExpect(status().isOk());
    }

    @Test
    void addService201Duplicate409AndSameCodeAllowedOnOtherBiller() throws Exception {
        JsonNode billerA = createBiller(uniqueCode("SVA"), "Service Owner A", "WATER");
        JsonNode billerB = createBiller(uniqueCode("SVB"), "Service Owner B", "WATER");
        String billerAId = billerA.get("id").asString();
        String serviceCode = uniqueCode("SVC") + "BILL";
        String body =
                """
                {"code":"%s","name":"Gas Bill","minAmount":"5.00","maxAmount":"5000.00","inputFields":[{"name":"account_number","label":"Account Number","pattern":"^[0-9]{9}$","required":true}],"reason":"New service"}
                """
                        .formatted(serviceCode);

        MvcResult created =
                postService(billerAId, body).andExpect(status().isCreated()).andReturn();
        JsonNode detail = objectMapper.readTree(created.getResponse().getContentAsString());
        JsonNode service = findService(detail, serviceCode);
        assertThat(service.get("active").asBoolean()).isTrue();
        assertThat(service.get("minAmount").asString()).isEqualTo("5.00");
        assertThat(service.get("maxAmount").asString()).isEqualTo("5000.00");
        assertThat(service.get("inputFields").get(0).get("name").asString())
                .isEqualTo("account_number");
        assertThat(auditCount("SERVICE_CREATED", service.get("id").asString())).isEqualTo(1);

        postService(billerAId, body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SERVICE_CODE"));

        postService(billerB.get("id").asString(), body).andExpect(status().isCreated());

        postService(UUID.randomUUID().toString(), body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BILLER_NOT_FOUND"));
    }

    @Test
    void updateServiceAmountsAreCheckedAgainstStoredValues() throws Exception {
        JsonNode biller = createBiller(uniqueCode("AMT"), "Amount Owner", "ELECTRICITY");
        String billerId = biller.get("id").asString();
        MvcResult created =
                postService(
                                billerId,
                                "{\"code\":\"AMT_BILL\",\"name\":\"Amount Bill\","
                                        + "\"minAmount\":\"5.00\",\"maxAmount\":\"5000.00\","
                                        + "\"inputFields\":[],\"reason\":\"New service\"}")
                        .andExpect(status().isCreated())
                        .andReturn();
        String serviceId =
                findService(
                                objectMapper.readTree(created.getResponse().getContentAsString()),
                                "AMT_BILL")
                        .get("id")
                        .asString();

        // Only min sent, above the stored max: merged definition is invalid.
        patchService(billerId, serviceId, "{\"minAmount\":\"6000.00\",\"reason\":\"raise min\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_SERVICE_DEFINITION"));

        MvcResult updated =
                patchService(
                                billerId,
                                serviceId,
                                "{\"minAmount\":\"10.00\",\"reason\":\"raise min\"}")
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.services[0].minAmount").value("10.00"))
                        .andExpect(jsonPath("$.services[0].maxAmount").value("5000.00"))
                        .andReturn();
        assertThat(
                        findService(
                                        objectMapper.readTree(
                                                updated.getResponse().getContentAsString()),
                                        "AMT_BILL")
                                .get("minAmount")
                                .asString())
                .isEqualTo("10.00");
        assertThat(auditCount("SERVICE_UPDATED", serviceId)).isEqualTo(1);

        // Only max sent, below the stored (new) min.
        patchService(billerId, serviceId, "{\"maxAmount\":\"5.00\",\"reason\":\"lower max\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_SERVICE_DEFINITION"));
    }

    @Test
    void replaceInputFieldsReusingExistingFieldNameWorks() throws Exception {
        JsonNode biller = createBiller(uniqueCode("FLD"), "Field Owner", "ELECTRICITY");
        String billerId = biller.get("id").asString();
        MvcResult created =
                postService(
                                billerId,
                                "{\"code\":\"FLD_BILL\",\"name\":\"Field Bill\","
                                        + "\"minAmount\":\"5.00\",\"maxAmount\":\"5000.00\","
                                        + "\"inputFields\":[{\"name\":\"meter_number\",\"label\":\"Meter\","
                                        + "\"pattern\":null,\"required\":true}],\"reason\":\"New service\"}")
                        .andExpect(status().isCreated())
                        .andReturn();
        String serviceId =
                findService(
                                objectMapper.readTree(created.getResponse().getContentAsString()),
                                "FLD_BILL")
                        .get("id")
                        .asString();

        // meter_number is reused with a new label: delete+flush+insert must not hit the UNIQUE.
        patchService(
                        billerId,
                        serviceId,
                        "{\"inputFields\":["
                                + "{\"name\":\"meter_number\",\"label\":\"Meter Number\","
                                + "\"pattern\":\"^[0-9]{11}$\",\"required\":true},"
                                + "{\"name\":\"extra_field\",\"label\":\"Extra\","
                                + "\"pattern\":null,\"required\":false}],\"reason\":\"redefine fields\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.services[0].inputFields.length()").value(2))
                .andExpect(jsonPath("$.services[0].inputFields[0].label").value("Meter Number"))
                .andExpect(jsonPath("$.services[0].inputFields[1].name").value("extra_field"));
        assertThat(auditCount("SERVICE_UPDATED", serviceId)).isEqualTo(1);

        patchService(
                        billerId,
                        serviceId,
                        "{\"inputFields\":["
                                + "{\"name\":\"meter_number\",\"label\":\"One\",\"pattern\":null,\"required\":true},"
                                + "{\"name\":\"meter_number\",\"label\":\"Two\",\"pattern\":null,\"required\":true}],"
                                + "\"reason\":\"duplicate fields\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_SERVICE_DEFINITION"));
        assertThat(auditCount("SERVICE_UPDATED", serviceId)).isEqualTo(1);
    }

    @Test
    void patchServiceOnUnknownBillerOrforeignServiceIs404ServiceNotFound() throws Exception {
        JsonNode billerA = createBiller(uniqueCode("FNA"), "Foreign A", "WATER");
        JsonNode billerB = createBiller(uniqueCode("FNB"), "Foreign B", "WATER");
        MvcResult created =
                postService(
                                billerA.get("id").asString(),
                                "{\"code\":\"FRN_BILL\",\"name\":\"Foreign Bill\","
                                        + "\"minAmount\":\"5.00\",\"maxAmount\":\"5000.00\","
                                        + "\"inputFields\":[],\"reason\":\"New service\"}")
                        .andExpect(status().isCreated())
                        .andReturn();
        String serviceId =
                findService(
                                objectMapper.readTree(created.getResponse().getContentAsString()),
                                "FRN_BILL")
                        .get("id")
                        .asString();

        patchService(
                        billerB.get("id").asString(),
                        serviceId,
                        "{\"name\":\"Hijack\",\"reason\":\"x-y-z\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SERVICE_NOT_FOUND"));

        // Unknown biller is SERVICE_NOT_FOUND here too (plan section 1.1), not BILLER_NOT_FOUND.
        patchService(
                        UUID.randomUUID().toString(),
                        serviceId,
                        "{\"name\":\"Hijack\",\"reason\":\"x-y-z\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SERVICE_NOT_FOUND"));

        patchService(
                        billerA.get("id").asString(),
                        UUID.randomUUID().toString(),
                        "{\"name\":\"Ghost\",\"reason\":\"x-y-z\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SERVICE_NOT_FOUND"));
    }

    @Test
    void sentCodeIsIgnoredAndStoredCodeNeverChanges() throws Exception {
        JsonNode created = createBiller(uniqueCode("COD"), "Code Keeper", "WATER");
        String billerId = created.get("id").asString();

        patchBiller(
                        billerId,
                        "{\"code\":\"HACKEDCO\",\"name\":\"Code Keeper Renamed\",\"reason\":\"rename\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(created.get("code").asString()))
                .andExpect(jsonPath("$.name").value("Code Keeper Renamed"));

        MvcResult serviceCreated =
                postService(
                                billerId,
                                "{\"code\":\"COD_BILL\",\"name\":\"Code Bill\","
                                        + "\"minAmount\":\"5.00\",\"maxAmount\":\"5000.00\","
                                        + "\"inputFields\":[],\"reason\":\"New service\"}")
                        .andExpect(status().isCreated())
                        .andReturn();
        String serviceId =
                findService(
                                objectMapper.readTree(
                                        serviceCreated.getResponse().getContentAsString()),
                                "COD_BILL")
                        .get("id")
                        .asString();

        patchService(
                        billerId,
                        serviceId,
                        "{\"code\":\"HACKED_SVC\",\"name\":\"Renamed Bill\",\"reason\":\"rename\"}")
                .andExpect(status().isOk());
        assertThat(
                        findService(getBillerDetail(UUID.fromString(billerId)), "COD_BILL")
                                .get("name")
                                .asString())
                .isEqualTo("Renamed Bill");
    }

    @Test
    void searchTreatsPercentAndUnderscoreAsLiteralCharacters() throws Exception {
        createBiller(uniqueCode("PCT"), "100% Coverage " + UUID.randomUUID(), "WATER");
        createBiller(uniqueCode("UND"), "Under_score " + UUID.randomUUID(), "WATER");

        // '%' must not act as the LIKE any-sequence wildcard: every hit really contains it.
        mockMvc.perform(
                        get("/api/v1/admin/billers")
                                .param("query", "%")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items[*].name").value(everyItem(containsString("%"))));

        // '_' must not act as the LIKE any-single-character wildcard.
        mockMvc.perform(
                        get("/api/v1/admin/billers")
                                .param("query", "_")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items[*].name").value(everyItem(containsString("_"))));
    }

    @Test
    void blankOrTooShortAfterTrimmingNamesAreRejectedAndNothingIsSaved() throws Exception {
        // "@Size(min = 2)" alone passes "  " and " a "; both must be 400, never saved trimmed.
        postBiller(
                        "{\"code\":\""
                                + uniqueCode("BLK")
                                + "\",\"name\":\"  \",\"category\":\"WATER\",\"reason\":\"New partner\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("name")));
        postBiller(
                        "{\"code\":\""
                                + uniqueCode("BLK")
                                + "\",\"name\":\" a \",\"category\":\"WATER\",\"reason\":\"New partner\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        JsonNode biller = createBiller(uniqueCode("BLK"), "Blank Name Owner", "WATER");
        String billerId = biller.get("id").asString();
        patchBiller(billerId, "{\"name\":\"  \",\"reason\":\"blank rename\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(getBillerDetail(UUID.fromString(billerId)).get("name").asString())
                .isEqualTo("Blank Name Owner");

        MvcResult created =
                postService(
                                billerId,
                                "{\"code\":\"BLK_BILL\",\"name\":\"Blank Bill\","
                                        + "\"minAmount\":\"5.00\",\"maxAmount\":\"5000.00\","
                                        + "\"inputFields\":[],\"reason\":\"New service\"}")
                        .andExpect(status().isCreated())
                        .andReturn();
        String serviceId =
                findService(
                                objectMapper.readTree(created.getResponse().getContentAsString()),
                                "BLK_BILL")
                        .get("id")
                        .asString();
        patchService(billerId, serviceId, "{\"name\":\"  \",\"reason\":\"blank rename\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(
                        findService(getBillerDetail(UUID.fromString(billerId)), "BLK_BILL")
                                .get("name")
                                .asString())
                .isEqualTo("Blank Bill");

        postService(
                        billerId,
                        "{\"code\":\"BLK_TWO\",\"name\":\" x \",\"minAmount\":\"5.00\","
                                + "\"maxAmount\":\"5000.00\",\"inputFields\":[],\"reason\":\"New service\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void validationFailuresAre400WithErrors() throws Exception {
        JsonNode biller = createBiller(uniqueCode("VAL"), "Validation Owner", "WATER");
        String billerId = biller.get("id").asString();

        postBiller(
                        "{\"code\":\"gasco\",\"name\":\"GasCo\",\"category\":\"WATER\",\"reason\":\"New partner\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("code")));

        postBiller(
                        "{\"code\":\""
                                + uniqueCode("VAL")
                                + "\",\"name\":\"GasCo\",\"category\":\"WATER\",\"reason\":\"ab\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("reason")));

        // Unknown category in the body: parsed against the BillerCategory enum, same 400 shape.
        postBiller(
                        "{\"code\":\""
                                + uniqueCode("VAL")
                                + "\",\"name\":\"GasCo\",\"category\":\"FIRE\",\"reason\":\"New partner\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("category")));
        patchBiller(billerId, "{\"category\":\"FIRE\",\"reason\":\"bad category\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("category")));

        postService(
                        billerId,
                        "{\"code\":\"VAL_BILL\",\"name\":\"Val Bill\",\"minAmount\":\"abc\","
                                + "\"maxAmount\":\"5000.00\",\"inputFields\":[],\"reason\":\"New service\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("minAmount")));

        postService(
                        billerId,
                        "{\"code\":\"VAL_BILL\",\"name\":\"Val Bill\",\"minAmount\":\"5.00\","
                                + "\"maxAmount\":\"5000.00\",\"inputFields\":[{\"name\":\"Meter\","
                                + "\"label\":\"Meter\",\"pattern\":null,\"required\":true}],\"reason\":\"New service\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("inputFields[0].name")));

        // A zero minimum passes the string format but is a domain rule (plan F8): 422 backstop.
        postService(
                        billerId,
                        "{\"code\":\"VAL_BILL\",\"name\":\"Val Bill\",\"minAmount\":\"0.00\","
                                + "\"maxAmount\":\"5000.00\",\"inputFields\":[],\"reason\":\"New service\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_SERVICE_DEFINITION"));

        patchBiller(billerId, "{\"name\":\"No Reason\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
