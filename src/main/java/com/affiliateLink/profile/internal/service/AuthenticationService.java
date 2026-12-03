package com.affiliateLink.profile.internal.service;

import com.affiliateLink.common.AuthenticationFailedException;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.LoginResponse;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthenticationService {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationService.class);

    private final AuthenticationManager authenticationManager;
    private final ProfileRepository profileRepository;
    private final JwtService jwtService;

    public AuthenticationService(
            AuthenticationManager authenticationManager,
            ProfileRepository profileRepository,
            JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.profileRepository = profileRepository;
        this.jwtService = jwtService;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {

        authenticate(request);

        Profile profile = profileRepository.findByEmail(request.email())
                .orElseThrow(() ->
                        new AuthenticationFailedException("Invalid email or password"));

        if (profile.getPassword() == null) {
            throw new AuthenticationFailedException(
                    "This account cannot log in because it has no password");
        }

        if (profile.getStatu() != status.ACTIVE) {
            throw new AuthenticationFailedException("Account is not active");
        }

        String accessToken = jwtService.generateAccessToken(profile);
        String refreshToken = jwtService.generateRefreshToken(profile);

        log.info("User logged in: {}", profile.getEmail());

        return new LoginResponse(
                accessToken,
                refreshToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds()
        );
    }

    private void authenticate(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.email(),
                            request.password()
                    )
            );
        } catch (DisabledException exception) {
            throw new AuthenticationFailedException("Account is not active");
        } catch (AuthenticationException exception) {
            throw new AuthenticationFailedException("Invalid email or password");
        }
    }
}
