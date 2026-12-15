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
import com.paylink.payments.application.AdminDashboardService;
import com.paylink.payments.application.PaymentOrchestrator;
import com.paylink.payments.application.PaymentReadService;
import com.paylink.payments.application.PaymentReadService.AgentPaymentReceiptInfo;
import com.paylink.payments.application.PaymentReadService.PaymentDetailInfo;
import com.paylink.payments.application.PaymentReadService.PaymentSummaryInfo;
import com.paylink.payments.application.RefundService;
import com.paylink.payments.domain.DailyTotalsCalculator.BillerTotals;
import com.paylink.payments.domain.DailyTotalsCalculator.DailyTotals;
import com.paylink.payments.domain.PaymentEvent;
import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundStatus;
import com.paylink.shared.Money;
import com.paylink.shared.security.PayLinkUser;
import com.paylink.shared.security.SecurityConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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

/** MockMvc + Spring Security tests for FR-17 (Agent), FR-20/FR-27 (Support), and FR-28 (Admin). */
@WebMvcTest({
    AgentPaymentController.class,
    SupportPaymentController.class,
    AdminDashboardController.class
})
@Import(SecurityConfig.class)
class AgentSupportAdminControllerTest {

    private static final UUID CUSTOMER_ID = UUID.fromString("33333333-0000-4000-8000-000000000001");
    private static final UUID AGENT_ID = UUID.fromString("33333333-0000-4000-8000-000000000002");
    private static final UUID SUPPORT_ID = UUID.fromString("33333333-0000-4000-8000-000000000003");
    private static final UUID ADMIN_ID = UUID.fromString("33333333-0000-4000-8000-000000000004");
    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private PaymentOrchestrator paymentOrchestrator;
    @MockitoBean private PaymentReadService paymentReadService;
    @MockitoBean private RefundService refundService;
    @MockitoBean private AdminDashboardService adminDashboardService;
    @MockitoBean private UserDetailsService userDetailsService;

    @BeforeEach
    void stubUsers() {
        String hash = PasswordEncoderFactories.createDelegatingPasswordEncoder().encode("demo");
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("customer"))
                .thenReturn(
                        new PayLinkUser(CUSTOMER_ID, "customer", hash, "CUSTOMER", "Nadia Hassan"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("agent"))
                .thenReturn(new PayLinkUser(AGENT_ID, "agent", hash, "AGENT", "Karim Adel"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("support"))
                .thenReturn(new PayLinkUser(SUPPORT_ID, "support", hash, "SUPPORT", "Salma Nabil"));
        Mockito.lenient()
                .when(userDetailsService.loadUserByUsername("admin"))
                .thenReturn(new PayLinkUser(ADMIN_ID, "admin", hash, "ADMIN", "Tarek Mansour"));
    }

    @Test
    void agentPayReturnsReceiptWithCommissionAndDeniesOtherRolesWith403() throws Exception {
        UUID inquiryId = UUID.randomUUID();
        when(paymentOrchestrator.pay(any(), eq("AGT-KEY-1")))
                .thenReturn(
                        new PaymentResult(
                                "PAY-AGT-1", PaymentStatus.COMPLETED, Money.of("352.50"), null));
        when(paymentReadService.getAgentReceipt("PAY-AGT-1"))
                .thenReturn(
                        new AgentPaymentReceiptInfo(
                                "PAY-AGT-1",
                                PaymentStatus.COMPLETED,
                                Money.of("350.00"),
                                Money.of("2.50"),
                                Money.of("352.50"),
                                Money.of("1.00"),
                                null,
                                NOW));

        String body =
                "{\"inquiryId\":\"" + inquiryId + "\",\"customerId\":\"" + CUSTOMER_ID + "\"}";

        mockMvc.perform(
                        post("/api/v1/agent/payments")
                                .with(httpBasic("agent", "demo"))
                                .header("Idempotency-Key", "AGT-KEY-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("PAY-AGT-1"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.commissionEarned").value("1.00"));

        for (String forbiddenUser : List.of("customer", "support", "admin")) {
            mockMvc.perform(
                            post("/api/v1/agent/payments")
                                    .with(httpBasic(forbiddenUser, "demo"))
                                    .header("Idempotency-Key", "AGT-KEY-2")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void supportSearchDetailAndRefundDecisionsWorkForSupportAndReturn403ForCustomerAndAgent()
            throws Exception {
        UUID paymentId = UUID.randomUUID();
        PaymentSummaryInfo summary =
                new PaymentSummaryInfo(
                        paymentId,
                        "PAY-SUP-1",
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
                        RefundStatus.PENDING,
                        null,
                        NOW,
                        NOW);

        when(paymentReadService.searchForSupport(
                        "PAY-SUP", PaymentStatus.COMPLETED, "ELECTROCO", 0, 20))
                .thenReturn(new PageImpl<>(List.of(summary), PageRequest.of(0, 20), 1));
        when(paymentReadService.getForSupport("PAY-SUP-1"))
                .thenReturn(
                        new PaymentDetailInfo(
                                summary,
                                List.of(
                                        new PaymentEvent(
                                                UUID.randomUUID(),
                                                paymentId,
                                                PaymentStatus.SENT_TO_BILLER,
                                                PaymentStatus.COMPLETED,
                                                "Confirmed",
                                                NOW)),
                                null));
        when(refundService.approveRefund(
                        "PAY-SUP-1", "support", SUPPORT_ID, "SUPPORT", "Verified with biller"))
                .thenReturn(
                        RefundRequest.reconstitute(
                                UUID.randomUUID(),
                                paymentId,
                                RefundStatus.APPROVED,
                                "Double paid",
                                "Verified with biller",
                                CUSTOMER_ID,
                                SUPPORT_ID,
                                NOW,
                                NOW.plusSeconds(30)));
        when(refundService.declineRefund(
                        "PAY-SUP-1", "support", SUPPORT_ID, "SUPPORT", "Already consumed"))
                .thenReturn(
                        RefundRequest.reconstitute(
                                UUID.randomUUID(),
                                paymentId,
                                RefundStatus.DECLINED,
                                "Double paid",
                                "Already consumed",
                                CUSTOMER_ID,
                                SUPPORT_ID,
                                NOW,
                                NOW.plusSeconds(30)));

        mockMvc.perform(
                        get("/api/v1/support/payments")
                                .param("reference", "PAY-SUP")
                                .param("status", "COMPLETED")
                                .param("billerCode", "ELECTROCO")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].reference").value("PAY-SUP-1"));

        mockMvc.perform(
                        get("/api/v1/support/payments/PAY-SUP-1")
                                .with(httpBasic("support", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.reference").value("PAY-SUP-1"))
                .andExpect(jsonPath("$.events[0].fromStatus").value("SENT_TO_BILLER"))
                .andExpect(jsonPath("$.events[0].status").value("COMPLETED"));

        mockMvc.perform(
                        post("/api/v1/support/payments/PAY-SUP-1/refunds/approve")
                                .with(httpBasic("support", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Verified with biller\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(
                        post("/api/v1/support/payments/PAY-SUP-1/refunds/decline")
                                .with(httpBasic("support", "demo"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Already consumed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));

        for (String forbiddenUser : List.of("customer", "agent")) {
            mockMvc.perform(get("/api/v1/support/payments").with(httpBasic(forbiddenUser, "demo")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(
                            post("/api/v1/support/payments/PAY-SUP-1/refunds/approve")
                                    .with(httpBasic(forbiddenUser, "demo"))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"reason\":\"Unauthorized\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminDashboardReturnsDailyTotalsForAdminAnd403ForAllOtherRoles() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 15);
        when(adminDashboardService.dailyTotals(date))
                .thenReturn(
                        new DailyTotals(
                                date,
                                5,
                                Money.of("12.50"),
                                Money.of("2.00"),
                                1,
                                List.of(new BillerTotals("ELECTROCO", 5, 1, Money.of("1400.00")))));

        mockMvc.perform(
                        get("/api/v1/admin/dashboard")
                                .param("date", "2026-12-15")
                                .with(httpBasic("admin", "demo")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-15"))
                .andExpect(jsonPath("$.paymentsToday").value(5))
                .andExpect(jsonPath("$.feesEarned").value("12.50"))
                .andExpect(jsonPath("$.commissionsPaid").value("2.00"))
                .andExpect(jsonPath("$.failuresToday").value(1))
                .andExpect(jsonPath("$.billerBreakdown[0].billerCode").value("ELECTROCO"))
                .andExpect(jsonPath("$.billerBreakdown[0].volume").value("1400.00"));

        for (String forbiddenUser : List.of("customer", "agent", "support")) {
            mockMvc.perform(get("/api/v1/admin/dashboard").with(httpBasic(forbiddenUser, "demo")))
                    .andExpect(status().isForbidden());
        }
    }
}
