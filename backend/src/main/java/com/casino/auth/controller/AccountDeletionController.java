package com.casino.auth.controller;

import java.security.Principal;
import java.util.UUID;

import com.casino.auth.dto.DeleteAccountRequest;
import com.casino.auth.service.AccountDeletionService;
import com.casino.auth.service.SessionSignInService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-service account deletion ({@code Users} tag of {@code openapi.yaml}). Players only
 * ({@code SecurityConfig}); a session and the CSRF token are required like for every unsafe method.
 * After the deletion the current session ends and its cookies are deleted, as at logout.
 */
@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "Users")
class AccountDeletionController {

    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String PROBLEM_DETAIL = "#/components/schemas/ProblemDetail";

    private final AccountDeletionService accountDeletionService;
    private final SessionSignInService sessionSignInService;

    AccountDeletionController(AccountDeletionService accountDeletionService, SessionSignInService sessionSignInService) {
        this.accountDeletionService = accountDeletionService;
        this.sessionSignInService = sessionSignInService;
    }

    @PostMapping(path = "/deletion", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteCurrentUser", summary = "Delete the signed-in player's account",
            security = @SecurityRequirement(name = "sessionCookie"))
    @ApiResponse(responseCode = "204", description = "Account deleted; every session of the user ended")
    @ApiResponse(responseCode = "400", description = "Invalid request",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "No valid session, or the password is wrong",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or not a player",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Too many failed password attempts",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    void deleteCurrentUser(@Valid @RequestBody DeleteAccountRequest request,
                           @Parameter(hidden = true) Principal principal,
                           @Parameter(hidden = true) HttpServletRequest httpRequest,
                           @Parameter(hidden = true) HttpServletResponse httpResponse) {
        accountDeletionService.deleteAccount(UUID.fromString(principal.getName()), request.password(), httpRequest.getRemoteAddr());
        sessionSignInService.signOut(httpRequest, httpResponse);
    }
}
