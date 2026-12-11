package com.paylink.integration.application;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class IntegrationResilienceConfiguration {

    /** Creates one isolated worker pool for every biller key present in configuration. */
    @Bean(destroyMethod = "close")
    public BillerExecutorPools billerExecutorPools(IntegrationProperties properties) {
        Map<String, ExecutorService> pools = new LinkedHashMap<>();
        IntegrationProperties.Executor executor = properties.executor();
        for (String configuredBiller : properties.billers().keySet()) {
            String biller = configuredBiller.toLowerCase(Locale.ROOT);
            pools.put(
                    biller,
                    new ThreadPoolExecutor(
                            executor.corePoolSize(),
                            executor.maxPoolSize(),
                            executor.keepAlive().toMillis(),
                            TimeUnit.MILLISECONDS,
                            new SynchronousQueue<>(),
                            task -> {
                                Thread thread = new Thread(task, "paylink-" + biller + "-call");
                                thread.setDaemon(true);
                                return thread;
                            },
                            new ThreadPoolExecutor.AbortPolicy()));
        }
        return new BillerExecutorPools(pools);
    }
}
