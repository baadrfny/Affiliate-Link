package com.affiliateLink.profile.internal.controller;

import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.LoginResponse;
import com.affiliateLink.profile.internal.dto.RefreshTokenRequest;
import com.affiliateLink.profile.internal.dto.RefreshTokenResponse;
import com.affiliateLink.profile.internal.service.AuthenticationService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationController.class);

    private final AuthenticationService authenticationService;

    public AuthenticationController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {
        log.debug("POST /api/auth/login");
        return ResponseEntity.ok(authenticationService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshTokenResponse> refresh(
            @Valid @RequestBody RefreshTokenRequest request) {
        log.debug("POST /api/auth/refresh");
        return ResponseEntity.ok(authenticationService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @Valid @RequestBody RefreshTokenRequest request,
            Authentication authentication) {
        log.debug("POST /api/auth/logout");
        authenticationService.logout(request, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
