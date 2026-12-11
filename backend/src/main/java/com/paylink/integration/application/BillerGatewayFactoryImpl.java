package com.paylink.integration.application;

import com.paylink.integration.BillerGateway;
import com.paylink.integration.BillerGatewayFactory;
import com.paylink.shared.NotFoundException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Resolves adapters from Spring beans, so adding a biller does not edit the factory. */
@Component
public class BillerGatewayFactoryImpl implements BillerGatewayFactory {

    private final Map<String, BillerGateway> gateways;

    public BillerGatewayFactoryImpl(List<BillerGateway> adapters) {
        this.gateways =
                adapters.stream()
                        .collect(
                                Collectors.toUnmodifiableMap(
                                        adapter -> adapter.billerCode().toUpperCase(Locale.ROOT),
                                        Function.identity()));
    }

    @Override
    public BillerGateway forBiller(String billerCode) {
        if (billerCode == null || billerCode.isBlank()) {
            throw new NotFoundException("UNKNOWN_BILLER", "Biller code is required");
        }
        BillerGateway gateway = gateways.get(billerCode.trim().toUpperCase(Locale.ROOT));
        if (gateway == null) {
            throw new NotFoundException("UNKNOWN_BILLER", "Unknown biller code: " + billerCode);
        }
        return gateway;
    }
}
