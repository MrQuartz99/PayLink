package com.paylink.payments.persistence;

import com.paylink.payments.domain.BillInquiry;
import com.paylink.payments.domain.BillInquiryRepository;
import com.paylink.shared.Money;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** JPA adapter implementing {@link BillInquiryRepository}. */
@Repository
public class JpaBillInquiryRepositoryAdapter implements BillInquiryRepository {

    private static final TypeReference<Map<String, String>> MAP_TYPE = new TypeReference<>() {};

    private final BillInquiryJpaRepository jpaRepository;
    private final ObjectMapper objectMapper;

    public JpaBillInquiryRepositoryAdapter(
            BillInquiryJpaRepository jpaRepository, ObjectMapper objectMapper) {
        this.jpaRepository = jpaRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(BillInquiry inquiry) {
        String inputsJson = objectMapper.writeValueAsString(inquiry.inputs());
        BillInquiryEntity entity =
                new BillInquiryEntity(
                        inquiry.id(),
                        inquiry.reference(),
                        inquiry.customerId(),
                        inquiry.serviceId(),
                        inquiry.billerCode(),
                        inquiry.accountNumber(),
                        inquiry.customerName(),
                        inputsJson,
                        inquiry.billAmount().amount(),
                        inquiry.fee().amount(),
                        inquiry.total().amount(),
                        inquiry.expiresAt(),
                        inquiry.createdAt());
        jpaRepository.save(entity);
    }

    @Override
    public Optional<BillInquiry> findById(UUID id) {
        return jpaRepository.findById(id).map(this::toDomain);
    }

    private BillInquiry toDomain(BillInquiryEntity entity) {
        Map<String, String> inputs =
                entity.getInputsJson() == null || entity.getInputsJson().isBlank()
                        ? Map.of()
                        : objectMapper.readValue(entity.getInputsJson(), MAP_TYPE);
        return new BillInquiry(
                entity.getId(),
                entity.getReference(),
                entity.getCustomerId(),
                entity.getServiceId(),
                entity.getBillerCode(),
                entity.getAccountNumber(),
                entity.getCustomerName(),
                inputs,
                Money.of(entity.getBillAmount()),
                Money.of(entity.getFee()),
                Money.of(entity.getTotal()),
                entity.getExpiresAt(),
                entity.getCreatedAt());
    }
}
