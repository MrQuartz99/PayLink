package com.paylink.payments.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.payments.PaymentResult;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.application.PaymentOrchestrator;
import com.paylink.payments.application.PaymentReadService;
import com.paylink.payments.application.PaymentReadService.PaymentDetailInfo;
import com.paylink.payments.application.PaymentReadService.PaymentSummaryInfo;
import com.paylink.payments.application.RefundService;
import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.PaymentEvent;
import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundStatus;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.security.PayLinkUser;
import com.paylink.shared.security.SecurityConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PaymentController.class)
@Import(SecurityConfig.class)
class PaymentControllerTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("33333333-0000-4000-8000-000000000001");
    private static final UUID SERVICE_ID = UUID.fromString("22222222-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private PaymentOrchestrator paymentOrchestrator;
    @MockitoBean private PaymentReadService paymentReadService;
    @MockitoBean private RefundService refundService;
    @MockitoBean private UserDetailsService userDetailsService;

    @BeforeEach
    void stubLogin() {
        String demoHash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("demo");
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("customer"))
                .thenReturn(
                        new PayLinkUser(
                                CUSTOMER_ID, "customer", demoHash, "CUSTOMER", "Nadia Hassan"));
    }

    @Test
    void inquireReturns200WithMoneyFormattedAsStrings() throws Exception {
        UUID inquiryId = UUID.randomUUID();
        when(paymentOrchestrator.inquireDetails(any()))
                .thenReturn(
                        new BillInquiry(
                                inquiryId,
                                "INQ-1234",
                                CUSTOMER_ID,
                                SERVICE_ID,
                                "ELECTROCO",
                                "12345678901",
                                "Nadia Hassan",
                                Map.of("meter_number", "12345678901"),
                                Money.of("350.00"),
                                Money.of("2.50"),
                                Money.of("352.50"),
                                NOW.plusSeconds(900),
                                NOW));

        mockMvc.perform(
                        post("/api/v1/payments/inquiries")
                                .with(httpBasic("customer", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "serviceId": "22222222-0000-4000-8000-000000000001",
                                          "inputs": { "meter_number": "12345678901" }
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inquiryId").value(inquiryId.toString()))
                .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
                .andExpect(jsonPath("$.customerName").value("Nadia Hassan"))
                .andExpect(jsonPath("$.billAmount").value("350.00"))
                .andExpect(jsonPath("$.fee").value("2.50"))
                .andExpect(jsonPath("$.total").value("352.50"));
    }

    @Test
    void payReturns201WhenIdempotencyKeyProvided() throws Exception {
        UUID inquiryId = UUID.randomUUID();
        when(paymentOrchestrator.pay(any(), eq("KEY-1")))
                .thenReturn(
                        new PaymentResult(
                                "PAY-ABC12345", PaymentStatus.COMPLETED, Money.of("352.50"), null));

        mockMvc.perform(
                        post("/api/v1/payments")
                                .with(httpBasic("customer", "demo"))
                                .header("Idempotency-Key", "KEY-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + inquiryId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("PAY-ABC12345"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.total").value("352.50"));
    }

    @Test
    void payReturns400WhenIdempotencyKeyMissing() throws Exception {
        mockMvc.perform(
                        post("/api/v1/payments")
                                .with(httpBasic("customer", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
    }

    @Test
    void payReturns409OnIdempotencyKeyConflict() throws Exception {
        when(paymentOrchestrator.pay(any(), eq("KEY-DUP")))
                .thenThrow(
                        new ConflictException(
                                "IDEMPOTENCY_KEY_CONFLICT",
                                "Idempotency-Key was already used for a different request"));

        mockMvc.perform(
                        post("/api/v1/payments")
                                .with(httpBasic("customer", "demo"))
                                .header("Idempotency-Key", "KEY-DUP")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"inquiryId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));
    }

    @Test
    void listGetAndRequestRefundReturnExpectedResponses() throws Exception {
        UUID paymentId = UUID.randomUUID();
        PaymentSummaryInfo summary =
                new PaymentSummaryInfo(
                        paymentId,
                        "PAY-1001",
                        "ELECTROCO",
                        "ElectroCo",
                        "Electricity Bill",
                        CUSTOMER_ID,
                        "Nadia Hassan",
                        null,
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        Money.zero(),
                        PaymentStatus.COMPLETED,
                        null,
                        null,
                        NOW,
                        NOW.plusSeconds(2));
        when(paymentReadService.listForCustomer(CUSTOMER_ID, 0, 20))
                .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 20), 1));
        when(paymentReadService.getForCustomer(CUSTOMER_ID, "PAY-1001"))
                .thenReturn(
                        new PaymentDetailInfo(
                                summary,
                                List.of(
                                        new PaymentEvent(
                                                UUID.randomUUID(),
                                                paymentId,
                                                null,
                                                PaymentStatus.INITIATED,
                                                "Payment initiated",
                                                NOW),
                                        new PaymentEvent(
                                                UUID.randomUUID(),
                                                paymentId,
                                                PaymentStatus.SENT_TO_BILLER,
                                                PaymentStatus.COMPLETED,
                                                "Confirmed by biller",
                                                NOW.plusSeconds(2))),
                                null));
        when(refundService.requestRefund(CUSTOMER_ID, "PAY-1001", "Duplicate bill"))
                .thenReturn(
                        RefundRequest.reconstitute(
                                UUID.randomUUID(),
                                paymentId,
                                RefundStatus.PENDING,
                                "Duplicate bill",
                                null,
                                CUSTOMER_ID,
                                null,
                                NOW.plusSeconds(5),
                                null));

        mockMvc.perform(get("/api/v1/payments").with(httpBasic("customer", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].reference").value("PAY-1001"))
                .andExpect(jsonPath("$.items[0].total").value("352.50"));

        mockMvc.perform(get("/api/v1/payments/PAY-1001").with(httpBasic("customer", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.reference").value("PAY-1001"))
                .andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.events[1].status").value("COMPLETED"));

        mockMvc.perform(
                        post("/api/v1/payments/PAY-1001/refunds")
                                .with(httpBasic("customer", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Duplicate bill\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.requestReason").value("Duplicate bill"));
    }

    @Test
    void rejectsUnauthenticatedRequestsWith401() throws Exception {
        mockMvc.perform(get("/api/v1/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
