package com.paylink.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.ServeEvent;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.paylink.integration.application.BillerExecutorPools;
import com.paylink.integration.application.BillerGatewayFactoryImpl;
import com.paylink.integration.application.BillerResilienceExecutor;
import com.paylink.integration.application.IntegrationProperties;
import com.paylink.integration.application.IntegrationResilienceConfiguration;
import com.paylink.integration.aquaco.AquaCoBillerGateway;
import com.paylink.integration.electroco.ElectroCoBillerGateway;
import com.paylink.integration.netco.NetCoBillerGateway;
import com.paylink.integration.topupnet.TopUpNetBillerGateway;
import com.paylink.shared.Money;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class BillerAdaptersWireMockTest {

    private static final String ELECTROCO_API_SECRET = "local-dev-secret";

    private WireMockServer server;
    private BillerExecutorPools pools;
    private BillerResilienceExecutor resilience;
    private CircuitBreakerRegistry circuitBreakers;
    private IntegrationProperties properties;
    private tools.jackson.databind.ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        circuitBreakers = CircuitBreakerRegistry.ofDefaults();
        properties =
                new IntegrationProperties(
                        Duration.ofSeconds(10),
                        new IntegrationProperties.Executor(4, 20, Duration.ofSeconds(60)),
                        Map.of(
                                "electroco", endpoint(),
                                "aquaco", endpoint(),
                                "topupnet",
                                        new IntegrationProperties.BillerEndpoint(
                                                server.baseUrl(),
                                                "local-secret",
                                                "http://localhost/callback",
                                                Duration.ofMinutes(5)),
                                "netco", endpoint()));
        pools = new IntegrationResilienceConfiguration().billerExecutorPools(properties);
        resilience =
                new BillerResilienceExecutor(
                        circuitBreakers,
                        BulkheadRegistry.ofDefaults(),
                        TimeLimiterRegistry.ofDefaults(),
                        pools);
        objectMapper = JsonMapper.builder().build();
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.stop();
        if (pools != null) pools.close();
    }

    @Test
    void electroCoRestAdapterMapsInquiryAndPaymentResponses() throws GeneralSecurityException {
        server.stubFor(
                post(urlEqualTo("/v2/bills/inquire"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"biller_reference":"ELC-INQ-1","customer_name":"Ahmed Hassan","amount_due_piasters":"35000"}
                                                """)));
        server.stubFor(
                post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"status":"CONFIRMED","payment_reference":"PAY-1","biller_reference":"ELC-TXN-1","amount_piasters":"35000","message":"Paid"}
                                                """)));
        server.stubFor(
                get(urlEqualTo("/v2/bills/payments/PAY-1"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                """
                                                {"status":"CONFIRMED","payment_reference":"PAY-1","biller_reference":"ELC-TXN-1","amount_piasters":"35000","message":"Paid"}
                                                """)));

        ElectroCoBillerGateway gateway =
                new ElectroCoBillerGateway(
                        RestClient.builder(),
                        properties,
                        resilience,
                        objectMapper,
                        ELECTROCO_API_SECRET);

        BillInquiryResponse inquiry =
                gateway.inquire(
                        new BillInquiryRequest(
                                "INQ-1",
                                "ELECTRICITY_BILL",
                                Map.of("meter_number", "12345678901")));
        BillPaymentResponse payment =
                gateway.pay(
                        new BillPaymentRequest(
                                "PAY-1",
                                "ELECTRICITY_BILL",
                                Map.of("meter_number", "12345678901"),
                                Money.of("350.00")));
        BillPaymentResponse status = gateway.queryStatus("PAY-1");

        assertEquals("350.00", inquiry.amountDue().toJson());
        assertEquals("Ahmed Hassan", inquiry.customerName());
        assertEquals(BillerOutcome.CONFIRMED, payment.outcome());
        assertEquals("ELC-TXN-1", payment.billerReference());
        assertEquals(BillerOutcome.CONFIRMED, status.outcome());
        assertEquals("ELC-TXN-1", status.billerReference());

        server.verify(
                postRequestedFor(urlEqualTo("/v2/bills/inquire"))
                        .withRequestBody(containing("\"meter_id\":\"12345678901\""))
                        .withHeader("X-ElectroCo-Timestamp", matching(".+"))
                        .withHeader("X-ElectroCo-Signature", matching("sha256=[0-9a-f]{64}")));
        server.verify(
                postRequestedFor(urlEqualTo("/v2/bills/pay"))
                        .withRequestBody(containing("\"amount_piasters\":\"35000\""))
                        .withHeader("X-ElectroCo-Timestamp", matching(".+"))
                        .withHeader("X-ElectroCo-Signature", matching("sha256=[0-9a-f]{64}")));
        server.verify(
                getRequestedFor(urlEqualTo("/v2/bills/payments/PAY-1"))
                        .withHeader("X-ElectroCo-Timestamp", matching(".+"))
                        .withHeader("X-ElectroCo-Signature", matching("sha256=[0-9a-f]{64}")));
        assertValidElectroCoSignature("POST", "/v2/bills/inquire");
        assertValidElectroCoSignature("POST", "/v2/bills/pay");
        assertValidElectroCoSignature("GET", "/v2/bills/payments/PAY-1");
    }

    @Test
    void aquaCoSoapAdapterMapsInquiryAndHardCaseThreeFault() {
        String inquiryXml =
                """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tns="http://aquaco.eg/billing/v1">
                  <soapenv:Body><tns:InquireBillResponse><tns:BillerReference>AQU-INQ-1</tns:BillerReference><tns:SubscriberName>Nadia Khalil</tns:SubscriberName><tns:AmountDue>350.00</tns:AmountDue></tns:InquireBillResponse></soapenv:Body>
                </soapenv:Envelope>
                """;
        String faultXml =
                """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:tns="http://aquaco.eg/billing/v1">
                  <soapenv:Body><soapenv:Fault><faultcode>soapenv:Client</faultcode><faultstring>Amount too high</faultstring><detail><tns:AquaCoFault><tns:ErrorCode>AQU_AMOUNT_EXCEEDS_BILL</tns:ErrorCode><tns:Message>Amount exceeds bill</tns:Message></tns:AquaCoFault></detail></soapenv:Fault></soapenv:Body>
                </soapenv:Envelope>
                """;
        server.stubFor(
                post(urlEqualTo("/soap"))
                        .withRequestBody(containing("InquireBillRequest"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "text/xml")
                                        .withBody(inquiryXml)));
        server.stubFor(
                post(urlEqualTo("/soap"))
                        .withRequestBody(containing("PayBillRequest"))
                        .willReturn(
                                aResponse()
                                        .withStatus(500)
                                        .withHeader("Content-Type", "text/xml")
                                        .withBody(faultXml)));

        AquaCoBillerGateway gateway =
                new AquaCoBillerGateway(RestClient.builder(), properties, resilience);
        BillInquiryResponse inquiry =
                gateway.inquire(
                        new BillInquiryRequest(
                                "INQ-2", "WATER_BILL", Map.of("account_number", "987654321")));
        BillPaymentResponse payment =
                gateway.pay(
                        new BillPaymentRequest(
                                "PAY-2",
                                "WATER_BILL",
                                Map.of("account_number", "987654321"),
                                Money.of("400.00")));

        assertEquals("350.00", inquiry.amountDue().toJson());
        assertEquals(BillerOutcome.REFUSED, payment.outcome());
        assertEquals("AMOUNT_EXCEEDS_BILL", payment.errorCode());
        assertEquals(
                0, circuitBreakers.circuitBreaker("aquaco").getMetrics().getNumberOfFailedCalls());
        server.verify(
                postRequestedFor(urlEqualTo("/soap"))
                        .withHeader("SOAPAction", containing("InquireBill")));
        server.verify(
                postRequestedFor(urlEqualTo("/soap"))
                        .withHeader("SOAPAction", containing("PayBill")));
    }

    @Test
    void electroCoMapsOnlyItsOwnErrorCodes() {
        server.stubFor(
                post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withStatus(422)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                "{\"status\":\"REFUSED\",\"error_code\":\"ELC_INVALID_METER\"}")));
        ElectroCoBillerGateway gateway =
                new ElectroCoBillerGateway(
                        RestClient.builder(),
                        properties,
                        resilience,
                        objectMapper,
                        ELECTROCO_API_SECRET);

        BillPaymentResponse result =
                gateway.pay(
                        new BillPaymentRequest(
                                "PAY-ELC-REFUSED",
                                "ELECTRICITY_BILL",
                                Map.of("meter_number", "12345678901"),
                                Money.of("350.00")));

        assertEquals(BillerOutcome.REFUSED, result.outcome());
        assertEquals("INVALID_ACCOUNT", result.errorCode());
    }

    @Test
    void factoryAutoDiscoversTopUpNetAndNetCoAdapters() {
        BillerGatewayFactory factory =
                new BillerGatewayFactoryImpl(
                        List.of(
                                new ElectroCoBillerGateway(
                                        RestClient.builder(),
                                        properties,
                                        resilience,
                                        objectMapper,
                                        ELECTROCO_API_SECRET),
                                new AquaCoBillerGateway(
                                        RestClient.builder(), properties, resilience),
                                new TopUpNetBillerGateway(
                                        RestClient.builder(), properties, resilience, objectMapper),
                                new NetCoBillerGateway(
                                        RestClient.builder(),
                                        properties,
                                        resilience,
                                        objectMapper)));

        assertNotNull(factory.forBiller("TOPUPNET"));
        assertEquals("NETCO", factory.forBiller("netco").billerCode());
    }

    @Test
    void netCoBatchAdapterSubmitsCsvAndReadsCsvStatus() {
        server.stubFor(
                post(urlEqualTo("/v1/batches/payments"))
                        .willReturn(
                                aResponse()
                                        .withStatus(202)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                "{\"status\":\"ACCEPTED\",\"batchId\":\"NET-BATCH-1\"}")));
        server.stubFor(
                get(urlEqualTo("/v1/batches/results?paymentRef=PAY-3"))
                        .willReturn(
                                aResponse()
                                        .withStatus(200)
                                        .withHeader("Content-Type", "text/csv")
                                        .withBody(
                                                "payment_ref,biller_reference,subscriber_id,amount,currency,status,error_code,message,processed_at\nPAY-3,NET-TXN-3,ABCD1234,350.00,EGP,CONFIRMED,,,2026-12-08T10:00:00Z\n")));
        NetCoBillerGateway gateway =
                new NetCoBillerGateway(RestClient.builder(), properties, resilience, objectMapper);

        BillPaymentResponse accepted =
                gateway.pay(
                        new BillPaymentRequest(
                                "PAY-3",
                                "INTERNET_BILL",
                                Map.of("subscriber_id", "ABCD1234"),
                                Money.of("350.00")));
        BillPaymentResponse status = gateway.queryStatus("PAY-3");

        assertEquals(BillerOutcome.ACCEPTED_PENDING, accepted.outcome());
        assertEquals(BillerOutcome.CONFIRMED, status.outcome());
    }

    @Test
    void topUpNetAsyncPaymentReturnsAcceptedPending() {
        server.stubFor(
                post(urlEqualTo("/v1/topups"))
                        .willReturn(
                                aResponse()
                                        .withStatus(202)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                "{\"status\":\"ACCEPTED\",\"paymentRef\":\"PAY-TOP-1\",\"billerReference\":\"TOP-REQ-1\"}")));
        TopUpNetBillerGateway gateway =
                new TopUpNetBillerGateway(
                        RestClient.builder(), properties, resilience, objectMapper);

        BillPaymentResponse result =
                gateway.pay(
                        new BillPaymentRequest(
                                "PAY-TOP-1",
                                "MOBILE_TOPUP",
                                Map.of("phone_number", "01012345678"),
                                Money.of("50.00")));

        assertEquals(BillerOutcome.ACCEPTED_PENDING, result.outcome());
        assertEquals("TOP-REQ-1", result.billerReference());
    }

    @Test
    void electroCoTwelveSecondDelayReturnsNoAnswerAtTenSecondTimeout() {
        server.stubFor(
                post(urlEqualTo("/v2/bills/pay"))
                        .willReturn(
                                aResponse()
                                        .withFixedDelay(12_000)
                                        .withHeader("Content-Type", "application/json")
                                        .withBody(
                                                "{\"status\":\"CONFIRMED\",\"payment_reference\":\"PAY-SLOW\",\"biller_reference\":\"ELC-SLOW\"}")));
        TimeLimiterConfig tenSecondLimit =
                TimeLimiterConfig.custom()
                        .timeoutDuration(Duration.ofSeconds(10))
                        .cancelRunningFuture(true)
                        .build();
        BillerResilienceExecutor tenSecondResilience =
                new BillerResilienceExecutor(
                        CircuitBreakerRegistry.ofDefaults(),
                        BulkheadRegistry.ofDefaults(),
                        TimeLimiterRegistry.of(tenSecondLimit),
                        pools);
        ElectroCoBillerGateway gateway =
                new ElectroCoBillerGateway(
                        RestClient.builder(),
                        properties,
                        tenSecondResilience,
                        objectMapper,
                        ELECTROCO_API_SECRET);

        BillPaymentResponse result =
                gateway.pay(
                        new BillPaymentRequest(
                                "PAY-SLOW",
                                "ELECTRICITY_BILL",
                                Map.of("meter_number", "12345678901"),
                                Money.of("350.00")));

        assertEquals(BillerOutcome.NO_ANSWER, result.outcome());
        assertEquals("BILLER_TIMEOUT", result.errorCode());
    }

    private void assertValidElectroCoSignature(String method, String path)
            throws GeneralSecurityException {
        LoggedRequest request =
                server.getAllServeEvents().stream()
                        .map(ServeEvent::getRequest)
                        .filter(
                                candidate ->
                                        candidate.getMethod().getName().equals(method)
                                                && candidate.getUrl().equals(path))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Expected request was not recorded"));
        String timestamp = request.getHeader("X-ElectroCo-Timestamp");
        String canonical = timestamp + "." + method + "." + path + "." + request.getBodyAsString();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(
                new SecretKeySpec(
                        ELECTROCO_API_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expected =
                "sha256="
                        + HexFormat.of()
                                .formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        assertEquals(expected, request.getHeader("X-ElectroCo-Signature"));
    }

    private IntegrationProperties.BillerEndpoint endpoint() {
        return new IntegrationProperties.BillerEndpoint(server.baseUrl(), null, null, null);
    }
}
