package com.paylink.integration;

/** Factory resolving the {@link BillerGateway} adapter for a given biller code. */
public interface BillerGatewayFactory {

    BillerGateway forBiller(String billerCode);
}
