package com.paylink.payments.application;

import com.paylink.accounts.CustomerProfile;
import com.paylink.accounts.CustomerService;
import com.paylink.catalog.BillerInfo;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.ServiceInfo;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentEvent;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundRequestRepository;
import com.paylink.payments.domain.RefundStatus;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only query service for customer, agent, and support payment views (FR-11, FR-17, FR-20). */
@Service
public class PaymentReadService {

    public record PaymentSummaryInfo(
            UUID id,
            String reference,
            String billerCode,
            String billerName,
            String serviceName,
            UUID customerId,
            String customerName,
            UUID agentId,
            Money billAmount,
            Money fee,
            Money total,
            Money agentCommission,
            PaymentStatus status,
            RefundStatus refundStatus,
            String failureReason,
            Instant createdAt,
            Instant updatedAt) {}

    public record PaymentDetailInfo(
            PaymentSummaryInfo payment, List<PaymentEvent> events, RefundRequest refundRequest) {}

    public record AgentPaymentReceiptInfo(
            String reference,
            PaymentStatus status,
            Money billAmount,
            Money fee,
            Money total,
            Money commissionEarned,
            String reason,
            Instant createdAt) {}

    private final PaymentRepository paymentRepository;
    private final RefundRequestRepository refundRequestRepository;
    private final CatalogService catalogService;
    private final CustomerService customerService;
    private final PaymentsProperties properties;

    public PaymentReadService(
            PaymentRepository paymentRepository,
            RefundRequestRepository refundRequestRepository,
            CatalogService catalogService,
            CustomerService customerService,
            PaymentsProperties properties) {
        this.paymentRepository = paymentRepository;
        this.refundRequestRepository = refundRequestRepository;
        this.catalogService = catalogService;
        this.customerService = customerService;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public Page<PaymentSummaryInfo> listForCustomer(UUID customerId, int page, int size) {
        int cappedSize = Math.min(size, properties.maxPageSize());
        List<Payment> payments = paymentRepository.findByCustomerId(customerId, page, cappedSize);
        long total = paymentRepository.countByCustomerId(customerId);
        Map<String, String> billerNames = billerNamesByCode();
        String customerName = safeCustomerName(customerId);
        List<PaymentSummaryInfo> items =
                payments.stream().map(p -> toSummary(p, billerNames, customerName)).toList();
        return new PageImpl<>(items, PageRequest.of(page, cappedSize), total);
    }

    @Transactional(readOnly = true)
    public PaymentDetailInfo getForCustomer(UUID customerId, String reference) {
        Payment payment =
                paymentRepository
                        .findByReference(reference)
                        .filter(p -> p.customerId().equals(customerId))
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + reference));
        Map<String, String> billerNames = billerNamesByCode();
        String customerName = safeCustomerName(customerId);
        RefundRequest refundRequest =
                refundRequestRepository.findByPaymentId(payment.id()).orElse(null);
        return new PaymentDetailInfo(
                toSummary(payment, billerNames, customerName, refundRequest),
                payment.events(),
                refundRequest);
    }

    @Transactional(readOnly = true)
    public Page<PaymentSummaryInfo> searchForSupport(
            String reference, PaymentStatus status, String billerCode, int page, int size) {
        int cappedSize = Math.min(size, properties.maxPageSize());
        List<Payment> payments =
                paymentRepository.search(reference, status, billerCode, page, cappedSize);
        long total = paymentRepository.countSearch(reference, status, billerCode);
        Map<String, String> billerNames = billerNamesByCode();
        List<PaymentSummaryInfo> items =
                payments.stream()
                        .map(p -> toSummary(p, billerNames, safeCustomerName(p.customerId())))
                        .toList();
        return new PageImpl<>(items, PageRequest.of(page, cappedSize), total);
    }

    @Transactional(readOnly = true)
    public PaymentDetailInfo getForSupport(String reference) {
        Payment payment =
                paymentRepository
                        .findByReference(reference)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + reference));
        Map<String, String> billerNames = billerNamesByCode();
        String customerName = safeCustomerName(payment.customerId());
        RefundRequest refundRequest =
                refundRequestRepository.findByPaymentId(payment.id()).orElse(null);
        return new PaymentDetailInfo(
                toSummary(payment, billerNames, customerName, refundRequest),
                payment.events(),
                refundRequest);
    }

    @Transactional(readOnly = true)
    public AgentPaymentReceiptInfo getAgentReceipt(String reference) {
        Payment payment =
                paymentRepository
                        .findByReference(reference)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + reference));
        Money commission = payment.commissionPaid() ? payment.agentCommission() : Money.zero();
        return new AgentPaymentReceiptInfo(
                payment.reference(),
                payment.status(),
                payment.billAmount(),
                payment.fee(),
                payment.total(),
                commission,
                payment.failureReason(),
                payment.createdAt());
    }

    private PaymentSummaryInfo toSummary(
            Payment payment, Map<String, String> billerNames, String customerName) {
        RefundRequest refundRequest =
                refundRequestRepository.findByPaymentId(payment.id()).orElse(null);
        return toSummary(payment, billerNames, customerName, refundRequest);
    }

    private PaymentSummaryInfo toSummary(
            Payment payment,
            Map<String, String> billerNames,
            String customerName,
            RefundRequest refundRequest) {
        String billerName = billerNames.getOrDefault(payment.billerCode(), payment.billerCode());
        String serviceName = safeServiceName(payment.serviceId(), payment.billerCode());
        return new PaymentSummaryInfo(
                payment.id(),
                payment.reference(),
                payment.billerCode(),
                billerName,
                serviceName,
                payment.customerId(),
                customerName,
                payment.agentId(),
                payment.billAmount(),
                payment.fee(),
                payment.total(),
                payment.agentCommission(),
                payment.status(),
                refundRequest != null ? refundRequest.status() : null,
                payment.failureReason(),
                payment.createdAt(),
                payment.updatedAt());
    }

    private Map<String, String> billerNamesByCode() {
        Map<String, String> map = new HashMap<>();
        for (BillerInfo biller : catalogService.activeBillers()) {
            map.put(biller.code(), biller.name());
        }
        return map;
    }

    private String safeServiceName(UUID serviceId, String fallback) {
        try {
            ServiceInfo service = catalogService.getService(serviceId);
            return service.name();
        } catch (NotFoundException ex) {
            return fallback;
        }
    }

    private String safeCustomerName(UUID customerId) {
        try {
            CustomerProfile profile = customerService.profileOf(customerId);
            return profile.fullName();
        } catch (NotFoundException ex) {
            return customerId.toString();
        }
    }
}
