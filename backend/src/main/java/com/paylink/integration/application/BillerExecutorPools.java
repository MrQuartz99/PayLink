package com.paylink.integration.application;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/** Separate worker pools prevent one slow biller from consuming another biller's threads. */
public final class BillerExecutorPools implements AutoCloseable {

    private final Map<String, ExecutorService> pools;

    public BillerExecutorPools(Map<String, ExecutorService> pools) {
        this.pools = Map.copyOf(pools);
    }

    public ExecutorService forBiller(String billerCode) {
        ExecutorService pool = pools.get(billerCode.toLowerCase(Locale.ROOT));
        if (pool == null) {
            throw new IllegalArgumentException(
                    "No worker pool configured for biller: " + billerCode);
        }
        return pool;
    }

    @Override
    public void close() {
        pools.values().forEach(ExecutorService::shutdownNow);
    }
}
