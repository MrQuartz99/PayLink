package com.paylink.integration.application;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Small HTTP helpers shared by the biller adapters. */
public final class BillerHttpSupport {

    private BillerHttpSupport() {}

    public static RestClient createClient(
            RestClient.Builder builder, String baseUrl, Duration timeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        // Keep the socket timeout above the TimeLimiter so Resilience4j controls the 10s boundary.
        requestFactory.setReadTimeout(timeout.plusSeconds(5));
        return builder.clone().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    public static HttpResult exchange(RestClient.RequestHeadersSpec<?> request) {
        return request.exchange(
                (ignoredRequest, response) -> {
                    try {
                        return new HttpResult(
                                response.getStatusCode().value(),
                                new String(
                                        response.getBody().readAllBytes(), StandardCharsets.UTF_8),
                                response.getHeaders());
                    } catch (IOException exception) {
                        throw new IllegalStateException(
                                "Could not read biller response", exception);
                    }
                });
    }

    /** Shared transient HTTP statuses; adapters may add their own protocol-specific rules. */
    public static boolean isTransientFailure(HttpResult response) {
        int status = response.status();
        return status >= 500 || status == 408 || status == 429;
    }

    public static RestClient.RequestBodySpec jsonPost(RestClient client, String path) {
        return client.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON);
    }

    public record HttpResult(int status, String body, HttpHeaders headers) {
        public boolean isSuccessful() {
            return status >= 200 && status < 300;
        }
    }
}
