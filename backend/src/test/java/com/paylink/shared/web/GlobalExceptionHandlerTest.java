package com.paylink.shared.web;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.NotFoundException;
import com.paylink.shared.security.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(GlobalExceptionHandlerTest.TestThrowingController.class)
@Import({
    SecurityConfig.class,
    GlobalExceptionHandler.class,
    GlobalExceptionHandlerTest.TestThrowingController.class
})
@WithMockUser
class GlobalExceptionHandlerTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void mapsNotFoundTo404WithCode() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BILLER_NOT_FOUND"));
    }

    @Test
    void mapsBusinessRuleTo422WithCode() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/business"))
                .andExpect(status().is(422))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void mapsConflictTo409WithCode() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void mapsValidationFailureTo400WithFieldErrors() throws Exception {
        mockMvc.perform(
                        post("/api/v1/test-errors/validate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void mapsUnreadableJsonTo400() throws Exception {
        mockMvc.perform(
                        post("/api/v1/test-errors/validate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void mapsAccessDeniedTo403() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void mapsBadParameterTypeTo400Not500() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/typed?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void mapsUnsupportedMediaTypeTo415Not500() throws Exception {
        mockMvc.perform(
                        post("/api/v1/test-errors/validate")
                                .contentType(MediaType.TEXT_PLAIN)
                                .content("name=x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void mapsUnknownRouteTo404Not500() throws Exception {
        mockMvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void mapsWrongMethodTo405Not500() throws Exception {
        mockMvc.perform(delete("/api/v1/test-errors/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void mapsUnexpectedExceptionTo500WithoutLeakingMessage() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    record SamplePayload(@NotBlank String name) {}

    @RestController
    @RequestMapping("/api/v1/test-errors")
    static class TestThrowingController {

        @GetMapping("/not-found")
        void notFound() {
            throw new NotFoundException("BILLER_NOT_FOUND", "Biller missing");
        }

        @GetMapping("/business")
        void business() {
            throw new BusinessRuleException("INSUFFICIENT_FUNDS", "Not enough balance");
        }

        @GetMapping("/conflict")
        void conflict() {
            throw new ConflictException("IDEMPOTENCY_CONFLICT", "Different request body");
        }

        @PostMapping("/validate")
        void validate(@Valid @RequestBody SamplePayload payload) {}

        @GetMapping("/forbidden")
        void forbidden() {
            throw new AccessDeniedException("Nope");
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("secret database password leaked");
        }

        @GetMapping("/typed")
        void typed(@RequestParam int page) {}
    }
}
