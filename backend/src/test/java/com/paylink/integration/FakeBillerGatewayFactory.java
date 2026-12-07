package com.paylink.integration;

import com.paylink.shared.NotFoundException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link BillerGatewayFactory};
 * the owner (Member C) keeps it in sync.
 */
public class FakeBillerGatewayFactory implements BillerGatewayFactory {

    private final Map<String, FakeBillerGateway> gateways = new ConcurrentHashMap<>();

    public FakeBillerGatewayFactory() {
        register("ELECTROCO");
        register("AQUACO");
        register("TOPUPNET");
        register("NETCO");
    }

    public FakeBillerGateway register(String billerCode) {
        return gateways.computeIfAbsent(billerCode, FakeBillerGateway::new);
    }

    @Override
    public BillerGateway forBiller(String billerCode) {
        FakeBillerGateway gateway = gateways.get(billerCode);
        if (gateway == null) {
            throw new NotFoundException("UNKNOWN_BILLER", "Unknown biller code: " + billerCode);
        }
        return gateway;
    }

    public FakeBillerGateway gateway(String billerCode) {
        return (FakeBillerGateway) forBiller(billerCode);
    }
}
