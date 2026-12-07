package com.paylink.catalog;

import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link CatalogService}; the
 * owner (Member A) keeps it in sync. Uses the exact seeded UUIDs from V1 migration.
 */
public class FakeCatalogService implements CatalogService {

    public static final UUID ELECTROCO_ID = UUID.fromString("11111111-0000-4000-8000-000000000001");
    public static final UUID AQUACO_ID = UUID.fromString("11111111-0000-4000-8000-000000000002");
    public static final UUID TOPUPNET_ID = UUID.fromString("11111111-0000-4000-8000-000000000003");
    public static final UUID NETCO_ID = UUID.fromString("11111111-0000-4000-8000-000000000004");

    public static final UUID ELECTROCO_BILL_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000001");
    public static final UUID AQUACO_BILL_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000002");
    public static final UUID TOPUPNET_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000003");
    public static final UUID NETCO_BILL_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000004");
    public static final UUID ELECTROCO_PREPAID_SERVICE_ID =
            UUID.fromString("22222222-0000-4000-8000-000000000005");

    private final List<BillerSeed> seeds;
    private final Set<String> disabledBillers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> disabledServices = ConcurrentHashMap.newKeySet();
    private final Map<UUID, ServiceSeed> servicesById = new ConcurrentHashMap<>();

    private record BillerSeed(UUID id, String code, String name, BillerCategory category) {}

    private record ServiceSeed(
            UUID id,
            UUID billerId,
            String billerCode,
            String code,
            String name,
            Money minAmount,
            Money maxAmount,
            List<InputFieldInfo> inputFields) {}

    public FakeCatalogService() {
        this.seeds =
                List.of(
                        new BillerSeed(
                                ELECTROCO_ID, "ELECTROCO", "ElectroCo", BillerCategory.ELECTRICITY),
                        new BillerSeed(AQUACO_ID, "AQUACO", "AquaCo", BillerCategory.WATER),
                        new BillerSeed(
                                TOPUPNET_ID, "TOPUPNET", "TopUpNet", BillerCategory.MOBILE_TOPUP),
                        new BillerSeed(NETCO_ID, "NETCO", "NetCo", BillerCategory.INTERNET));

        List<ServiceSeed> allServices =
                List.of(
                        new ServiceSeed(
                                ELECTROCO_BILL_SERVICE_ID,
                                ELECTROCO_ID,
                                "ELECTROCO",
                                "ELECTRICITY_BILL",
                                "Electricity Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new InputFieldInfo(
                                                "meter_number",
                                                "Meter Number",
                                                "^[0-9]{11}$",
                                                true))),
                        new ServiceSeed(
                                AQUACO_BILL_SERVICE_ID,
                                AQUACO_ID,
                                "AQUACO",
                                "WATER_BILL",
                                "Water Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new InputFieldInfo(
                                                "account_number",
                                                "Account Number",
                                                "^[0-9]{9}$",
                                                true))),
                        new ServiceSeed(
                                TOPUPNET_SERVICE_ID,
                                TOPUPNET_ID,
                                "TOPUPNET",
                                "MOBILE_TOPUP",
                                "Mobile Top-Up",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new InputFieldInfo(
                                                "phone_number",
                                                "Phone Number",
                                                "^01[0125][0-9]{8}$",
                                                true))),
                        new ServiceSeed(
                                NETCO_BILL_SERVICE_ID,
                                NETCO_ID,
                                "NETCO",
                                "INTERNET_BILL",
                                "Internet Bill",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new InputFieldInfo(
                                                "subscriber_id",
                                                "Subscriber ID",
                                                "^[A-Z0-9]{8}$",
                                                true))),
                        new ServiceSeed(
                                ELECTROCO_PREPAID_SERVICE_ID,
                                ELECTROCO_ID,
                                "ELECTROCO",
                                "PREPAID_CARD",
                                "Prepaid Card Recharge",
                                Money.of("5.00"),
                                Money.of("10000.00"),
                                List.of(
                                        new InputFieldInfo(
                                                "meter_number",
                                                "Meter Number",
                                                "^[0-9]{11}$",
                                                true))));

        for (ServiceSeed s : allServices) {
            servicesById.put(s.id(), s);
        }
        disabledServices.add(ELECTROCO_PREPAID_SERVICE_ID);
    }

    public void disableBiller(String billerCode) {
        disabledBillers.add(billerCode);
    }

    public void disableService(UUID serviceId) {
        disabledServices.add(serviceId);
    }

    @Override
    public List<BillerInfo> activeBillers() {
        return seeds.stream()
                .filter(b -> !disabledBillers.contains(b.code()))
                .map(
                        b ->
                                new BillerInfo(
                                        b.id(),
                                        b.code(),
                                        b.name(),
                                        b.category(),
                                        servicesById.values().stream()
                                                .filter(s -> s.billerId().equals(b.id()))
                                                .filter(s -> !disabledServices.contains(s.id()))
                                                .map(this::toServiceInfo)
                                                .toList()))
                .toList();
    }

    @Override
    public ServiceInfo getService(UUID serviceId) {
        ServiceSeed seed = servicesById.get(serviceId);
        if (seed == null) {
            throw new NotFoundException(
                    "SERVICE_NOT_FOUND", "Biller service not found: " + serviceId);
        }
        return toServiceInfo(seed);
    }

    private ServiceInfo toServiceInfo(ServiceSeed seed) {
        return new ServiceInfo(
                seed.id(),
                seed.billerId(),
                seed.billerCode(),
                seed.code(),
                seed.name(),
                seed.minAmount(),
                seed.maxAmount(),
                !disabledServices.contains(seed.id()),
                !disabledBillers.contains(seed.billerCode()),
                seed.inputFields());
    }
}
