package com.paylink.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.integration.application.BillerExecutorPools;
import com.paylink.integration.application.BillerGatewayFactoryImpl;
import com.paylink.integration.application.BillerResilienceExecutor;
import com.paylink.integration.application.IntegrationProperties;
import com.paylink.integration.application.IntegrationResilienceConfiguration;
import com.paylink.integration.netco.NetCoBillerGateway;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class HardCase8_NewBillerIntegrationTest {

    @Test
    void addingNetCoNeedsOnlyItsAdapterAndConfiguration() {
        IntegrationProperties properties =
                new IntegrationProperties(
                        Duration.ofSeconds(10),
                        new IntegrationProperties.Executor(1, 2, Duration.ofSeconds(30)),
                        Map.of("netco", endpoint()));
        // The pool is derived from configured biller keys; the test does not repeat the biller
        // list.
        BillerExecutorPools pools =
                new IntegrationResilienceConfiguration().billerExecutorPools(properties);

        try {
            assertNotNull(pools.forBiller("netco"));
            assertThrows(IllegalArgumentException.class, () -> pools.forBiller("electroco"));

            BillerResilienceExecutor resilience =
                    new BillerResilienceExecutor(
                            CircuitBreakerRegistry.ofDefaults(),
                            BulkheadRegistry.ofDefaults(),
                            TimeLimiterRegistry.ofDefaults(),
                            pools);
            NetCoBillerGateway netCo =
                    new NetCoBillerGateway(
                            RestClient.builder(),
                            properties,
                            resilience,
                            JsonMapper.builder().build());
            BillerGatewayFactory factory =
                    new BillerGatewayFactoryImpl(
                            List.of(new FakeBillerGateway("ELECTROCO"), netCo));

            assertEquals("NETCO", factory.forBiller("NETCO").billerCode());
            assertInstanceOf(NetCoBillerGateway.class, factory.forBiller("netco"));
            assertEquals("ELECTROCO", factory.forBiller("electroco").billerCode());
        } finally {
            pools.close();
        }
    }

    private static IntegrationProperties.BillerEndpoint endpoint() {
        return new IntegrationProperties.BillerEndpoint(
                "http://localhost:9090/netco", null, null, null);
    }
}
