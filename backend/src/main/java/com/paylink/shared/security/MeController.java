package com.paylink.shared.security;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Returns the profile of the currently authenticated user for the frontend shell. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Auth", description = "Authentication and current user endpoints")
public class MeController {

    private final SecurityProperties securityProperties;

    public MeController(SecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    @GetMapping("/me")
    @Operation(
            summary = "Get current user profile",
            description =
                    "Returns username, displayName, role, and subjectId for the authenticated"
                            + " caller.")
    @ApiResponse(responseCode = "200", description = "Authenticated user profile")
    @ApiResponse(responseCode = "401", description = "Missing or invalid credentials")
    public CurrentUser me(Authentication authentication) {
        return CurrentUser.from(authentication, securityProperties);
    }
}
