package com.paylink.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.paylink.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * NFR-7: every {@code /api/v1/admin/**} and {@code /api/v1/support/**} endpoint rejects the wrong
 * roles. Endpoints are discovered from the {@code requestMappingHandlerMapping} bean instead of
 * being listed by hand, so endpoints added by teammates (for example Member B's admin dashboard and
 * support payment APIs) are covered automatically as soon as they merge. Expected roles come from
 * the rules in {@code SecurityConfig}: {@code /admin/customers/**} is SUPPORT+ADMIN, every other
 * {@code /admin/**} is ADMIN only, {@code /support/**} is SUPPORT+ADMIN.
 *
 * <p>This complements {@code SecurityRulesTest} (a {@code @WebMvcTest} slice with stub endpoints);
 * this test runs against the real controllers and the seeded demo logins (password {@code demo}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminAndSupportAccessTest {

    private record Endpoint(HttpMethod method, String pathTemplate) {}

    @Autowired private MockMvc mockMvc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void everyAdminAndSupportEndpointRejectsWrongRoles() throws Exception {
        List<Endpoint> endpoints = discoverEndpoints();

        assertThat(endpoints).isNotEmpty();
        assertThat(endpoints)
                .extracting(endpoint -> endpoint.method() + " " + endpoint.pathTemplate())
                .contains(
                        "GET /api/v1/admin/billers",
                        "GET /api/v1/admin/audit-logs",
                        "GET /api/v1/admin/customers");

        List<String> failures = new ArrayList<>();
        for (Endpoint endpoint : endpoints) {
            String path = replacePathVariables(endpoint.pathTemplate());
            // CUSTOMER and AGENT are rejected everywhere under /admin/** and /support/**;
            // unauthenticated requests get 401.
            check(failures, endpoint, path, "customer", 403);
            check(failures, endpoint, path, "agent", 403);
            check(failures, endpoint, path, null, 401);
            // SUPPORT may use /support/** and /admin/customers/**, but no other /admin/** path.
            boolean adminCustomers =
                    path.equals("/api/v1/admin/customers")
                            || path.startsWith("/api/v1/admin/customers/");
            if (path.startsWith("/api/v1/admin/") && !adminCustomers) {
                check(failures, endpoint, path, "support", 403);
            }
            // Positive direction: the allowed roles must not be rejected either, otherwise an
            // endpoint that rejected everyone would pass the checks above. ADMIN is allowed on
            // every /admin/** and /support/** path; SUPPORT also on /support/** and
            // /admin/customers/**. The request reaches the controller (200/400/404/...), so the
            // assertion is only "not 401/403", whatever the random-UUID path produces.
            checkNotRejected(failures, endpoint, path, "admin");
            if (path.startsWith("/api/v1/support/") || adminCustomers) {
                checkNotRejected(failures, endpoint, path, "support");
            }
        }

        assertThat(failures)
                .as("admin/support role mismatches (endpoint, user, expected vs actual status)")
                .isEmpty();
    }

    private void check(
            List<String> failures, Endpoint endpoint, String path, String user, int expectedStatus)
            throws Exception {
        var request = request(endpoint.method(), path);
        if (user != null) {
            request = request.with(httpBasic(user, "demo"));
        }
        int actualStatus = mockMvc.perform(request).andReturn().getResponse().getStatus();
        if (actualStatus != expectedStatus) {
            failures.add(
                    endpoint.method()
                            + " "
                            + path
                            + " as "
                            + (user != null ? user : "anonymous")
                            + ": expected "
                            + expectedStatus
                            + " but was "
                            + actualStatus);
        }
    }

    private void checkNotRejected(
            List<String> failures, Endpoint endpoint, String path, String user) throws Exception {
        int actualStatus =
                mockMvc.perform(request(endpoint.method(), path).with(httpBasic(user, "demo")))
                        .andReturn()
                        .getResponse()
                        .getStatus();
        if (actualStatus == 401 || actualStatus == 403) {
            failures.add(
                    endpoint.method()
                            + " "
                            + path
                            + " as "
                            + user
                            + ": expected allowed role (not 401/403) but was "
                            + actualStatus);
        }
    }

    private List<Endpoint> discoverEndpoints() {
        TreeSet<Endpoint> endpoints =
                new TreeSet<>(
                        Comparator.comparing(Endpoint::pathTemplate)
                                .thenComparing(endpoint -> endpoint.method().name()));
        handlerMapping
                .getHandlerMethods()
                .keySet()
                .forEach(
                        (RequestMappingInfo info) -> {
                            if (info.getPathPatternsCondition() == null) {
                                return;
                            }
                            var methods = info.getMethodsCondition().getMethods();
                            List<HttpMethod> effectiveMethods =
                                    methods.isEmpty()
                                            ? List.of(HttpMethod.GET)
                                            : methods.stream()
                                                    .map(
                                                            method ->
                                                                    HttpMethod.valueOf(
                                                                            method.name()))
                                                    .toList();
                            for (var pattern : info.getPathPatternsCondition().getPatterns()) {
                                String path = pattern.getPatternString();
                                if (path.startsWith("/api/v1/admin/")
                                        || path.startsWith("/api/v1/support/")) {
                                    for (HttpMethod method : effectiveMethods) {
                                        endpoints.add(new Endpoint(method, path));
                                    }
                                }
                            }
                        });
        return List.copyOf(endpoints);
    }

    private String replacePathVariables(String pathTemplate) {
        return pathTemplate.replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
    }
}
