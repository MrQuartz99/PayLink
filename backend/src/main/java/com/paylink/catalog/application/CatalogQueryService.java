package com.paylink.catalog.application;

import com.paylink.catalog.BillerInfo;
import com.paylink.catalog.CatalogService;
import com.paylink.catalog.InputFieldInfo;
import com.paylink.catalog.ServiceInfo;
import com.paylink.catalog.domain.Biller;
import com.paylink.catalog.domain.BillerRepository;
import com.paylink.catalog.domain.BillerService;
import com.paylink.catalog.domain.InputField;
import com.paylink.shared.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application layer service implementing the {@link CatalogService} public API. Coordinates
 * read-only transactions and maps domain objects to public DTOs.
 */
@Service
@Transactional(readOnly = true)
public class CatalogQueryService implements CatalogService {

    private final BillerRepository billerRepository;

    public CatalogQueryService(BillerRepository billerRepository) {
        this.billerRepository = billerRepository;
    }

    @Override
    public List<BillerInfo> activeBillers() {
        return billerRepository.findAllActive().stream().map(this::toBillerInfo).toList();
    }

    @Override
    public ServiceInfo getService(UUID serviceId) {
        BillerRepository.ServiceWithBiller found =
                billerRepository
                        .findServiceById(serviceId)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "SERVICE_NOT_FOUND",
                                                "Biller service not found: " + serviceId));
        return toServiceInfo(found.service(), found.billerActive());
    }

    private BillerInfo toBillerInfo(Biller biller) {
        List<ServiceInfo> activeServices =
                biller.activeServices().stream()
                        .map(s -> toServiceInfo(s, biller.active()))
                        .toList();
        return new BillerInfo(
                biller.id(), biller.code(), biller.name(), biller.category(), activeServices);
    }

    private ServiceInfo toServiceInfo(BillerService service, boolean billerActive) {
        List<InputFieldInfo> fields =
                service.inputFields().stream().map(this::toInputFieldInfo).toList();
        return new ServiceInfo(
                service.id(),
                service.billerId(),
                service.billerCode(),
                service.code(),
                service.name(),
                service.minAmount(),
                service.maxAmount(),
                service.active(),
                billerActive,
                fields);
    }

    private InputFieldInfo toInputFieldInfo(InputField field) {
        return new InputFieldInfo(field.name(), field.label(), field.pattern(), field.required());
    }
}
