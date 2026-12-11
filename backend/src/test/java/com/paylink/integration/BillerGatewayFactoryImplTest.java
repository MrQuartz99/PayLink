package com.paylink.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.integration.application.BillerGatewayFactoryImpl;
import com.paylink.shared.NotFoundException;
import java.util.List;
import org.junit.jupiter.api.Test;

class BillerGatewayFactoryImplTest {

    @Test
    void resolvesAdaptersWithoutHardCodedSwitchStatements() {
        BillerGatewayFactory factory =
                new BillerGatewayFactoryImpl(
                        List.of(
                                new FakeBillerGateway("ELECTROCO"),
                                new FakeBillerGateway("AQUACO"),
                                new FakeBillerGateway("TOPUPNET"),
                                new FakeBillerGateway("NETCO")));

        assertEquals("NETCO", factory.forBiller("netco").billerCode());
        assertEquals("ELECTROCO", factory.forBiller(" ELECTROCO ").billerCode());
    }

    @Test
    void rejectsUnknownBillerCodes() {
        BillerGatewayFactory factory =
                new BillerGatewayFactoryImpl(List.of(new FakeBillerGateway("NETCO")));
        assertThrows(NotFoundException.class, () -> factory.forBiller("UNKNOWN"));
    }
}
