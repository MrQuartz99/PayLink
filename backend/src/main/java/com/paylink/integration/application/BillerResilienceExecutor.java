package com.paylink.integration.application;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import java.net.SocketTimeoutException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/** Applies a dedicated time limiter, bulkhead and circuit breaker to each biller call. */
@Component
public class BillerResilienceExecutor {

    private final CircuitBreakerRegistry circuitBreakers;
    private final BulkheadRegistry bulkheads;
    private final TimeLimiterRegistry timeLimiters;
    private final BillerExecutorPools executorPools;

    public BillerResilienceExecutor(
            CircuitBreakerRegistry circuitBreakers,
            BulkheadRegistry bulkheads,
            TimeLimiterRegistry timeLimiters,
            BillerExecutorPools executorPools) {
        this.circuitBreakers = circuitBreakers;
        this.bulkheads = bulkheads;
        this.timeLimiters = timeLimiters;
        this.executorPools = executorPools;
    }

    public <T> T execute(
            String billerCode, Supplier<T> operation, Function<Throwable, T> fallback) {
        CircuitBreaker circuitBreaker = circuitBreakers.circuitBreaker(billerCode);
        Bulkhead bulkhead = bulkheads.bulkhead(billerCode);
        Supplier<T> protectedCall =
                Bulkhead.decorateSupplier(
                        bulkhead, CircuitBreaker.decorateSupplier(circuitBreaker, operation));
        try {
            return timeLimiters
                    .timeLimiter(billerCode)
                    .executeFutureSupplier(
                            () ->
                                    CompletableFuture.supplyAsync(
                                            protectedCall, executorPools.forBiller(billerCode)));
        } catch (Exception exception) {
            Throwable cause = rootCause(exception);
            if (cause instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            if (cause instanceof BillerHttpResponseException responseException) {
                // The HTTP failure has already been recorded by CircuitBreaker; preserve its body
                // so the adapter can apply its own response contract.
                return castResponse(responseException.response());
            }
            return fallback.apply(cause);
        }
    }

    /** Runs an HTTP call using the adapter's own rule for which responses count as failures. */
    public BillerHttpSupport.HttpResult executeHttp(
            String billerCode, Supplier<BillerHttpSupport.HttpResult> operation) {
        return executeHttp(billerCode, operation, BillerHttpSupport::isTransientFailure);
    }

    public BillerHttpSupport.HttpResult executeHttp(
            String billerCode,
            Supplier<BillerHttpSupport.HttpResult> operation,
            Predicate<BillerHttpSupport.HttpResult> isFailureResponse) {
        return execute(
                billerCode,
                () -> {
                    BillerHttpSupport.HttpResult response = operation.get();
                    if (isFailureResponse.test(response)) {
                        throw new BillerHttpResponseException(response);
                    }
                    return response;
                },
                error -> {
                    Throwable cause = rootCause(error);
                    int status =
                            cause instanceof TimeoutException
                                            || cause instanceof SocketTimeoutException
                                    ? 504
                                    : 503;
                    return new BillerHttpSupport.HttpResult(status, "", new HttpHeaders());
                });
    }

    private static Throwable rootCause(Throwable exception) {
        Throwable result = exception;
        while (result.getCause() != null && result.getCause() != result) {
            result = result.getCause();
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static <T> T castResponse(BillerHttpSupport.HttpResult response) {
        return (T) response;
    }

    private static final class BillerHttpResponseException extends RuntimeException {

        private final BillerHttpSupport.HttpResult response;

        private BillerHttpResponseException(BillerHttpSupport.HttpResult response) {
            super("Biller HTTP response " + response.status());
            this.response = response;
        }

        private BillerHttpSupport.HttpResult response() {
            return response;
        }
    }
}
