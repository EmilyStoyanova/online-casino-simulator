package com.casino.auth.controller;

import com.casino.auth.dto.CheckEmailLinkRequest;
import com.casino.auth.dto.CompleteRegistrationRequest;
import com.casino.auth.dto.ConfirmEmailVerificationRequest;
import com.casino.auth.dto.RegistrationCompleted;
import com.casino.auth.dto.ResendEmailVerificationRequest;
import com.casino.auth.service.EmailVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The emailed-link operations of the {@code Authentication} tag of {@code openapi.yaml}. None of them
 * creates a session: the user signs in with {@code POST /api/v1/auth/login} afterwards.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
class EmailVerificationController {

    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String PROBLEM_DETAIL = "#/components/schemas/ProblemDetail";

    private final EmailVerificationService verificationService;

    EmailVerificationController(EmailVerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @PostMapping(path = "/registration/complete", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "completeRegistration", summary = "Complete a registration from its emailed link",
            security = @SecurityRequirement(name = "csrfHeader"))
    @ApiResponse(responseCode = "201", description = "Account created")
    @ApiResponse(responseCode = "400", description = "Invalid request or link",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or registration is closed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "The link was already used",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Too many link uses",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    RegistrationCompleted completeRegistration(@Valid @RequestBody CompleteRegistrationRequest request,
                                               @Parameter(hidden = true) HttpServletRequest httpRequest) {
        return new RegistrationCompleted(verificationService.completeRegistration(request, httpRequest.getRemoteAddr()));
    }

    @PostMapping(path = "/registration/check", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "checkRegistrationLink", summary = "Check a registration link without using it",
            security = @SecurityRequirement(name = "csrfHeader"))
    @ApiResponse(responseCode = "204", description = "The link can be used")
    @ApiResponse(responseCode = "400", description = "Invalid request or link",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token, or registration is closed",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "The link was already used",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Too many link uses",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    void checkRegistrationLink(@Valid @RequestBody CheckEmailLinkRequest request,
                               @Parameter(hidden = true) HttpServletRequest httpRequest) {
        verificationService.checkRegistrationLink(request.token(), httpRequest.getRemoteAddr());
    }

    @PostMapping(path = "/email-verification/check", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "checkEmailVerificationLink", summary = "Check an email verification link without using it",
            security = @SecurityRequirement(name = "csrfHeader"))
    @ApiResponse(responseCode = "204", description = "The link can be used")
    @ApiResponse(responseCode = "400", description = "Invalid request or link",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "The link was already used",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Too many link uses",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    void checkEmailVerificationLink(@Valid @RequestBody CheckEmailLinkRequest request,
                                    @Parameter(hidden = true) HttpServletRequest httpRequest) {
        verificationService.checkVerificationLink(request.token(), httpRequest.getRemoteAddr());
    }

    @PostMapping(path = "/email-verification/confirm", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "confirmEmailVerification", summary = "Verify the email address of an existing account",
            security = @SecurityRequirement(name = "csrfHeader"))
    @ApiResponse(responseCode = "204", description = "Verified")
    @ApiResponse(responseCode = "400", description = "Invalid request or link",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "401", description = "Wrong password",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "409", description = "The link was already used",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Too many attempts",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    void confirmEmailVerification(@Valid @RequestBody ConfirmEmailVerificationRequest request,
                                  @Parameter(hidden = true) HttpServletRequest httpRequest) {
        verificationService.confirmEmail(request, httpRequest.getRemoteAddr());
    }

    @PostMapping(path = "/email-verification/resend", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(operationId = "resendEmailVerification", summary = "Request a new verification or registration link",
            security = @SecurityRequirement(name = "csrfHeader"))
    @ApiResponse(responseCode = "202", description = "Accepted")
    @ApiResponse(responseCode = "400", description = "Invalid request",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "403", description = "Missing or invalid CSRF token",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    @ApiResponse(responseCode = "429", description = "Too many requests",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(ref = PROBLEM_DETAIL)))
    void resendEmailVerification(@Valid @RequestBody ResendEmailVerificationRequest request,
                                 @Parameter(hidden = true) HttpServletRequest httpRequest) {
        verificationService.resend(request, httpRequest.getRemoteAddr());
    }
}
