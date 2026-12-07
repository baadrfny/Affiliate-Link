package com.affiliateLink.profile.internal.service;

import com.affiliateLink.common.AuthenticationFailedException;
import com.affiliateLink.common.InvalidRefreshTokenException;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.LoginResponse;
import com.affiliateLink.profile.internal.dto.RefreshTokenRequest;
import com.affiliateLink.profile.internal.dto.RefreshTokenResponse;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.RefreshToken;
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
    private final RefreshTokenService refreshTokenService;

    public AuthenticationService(
            AuthenticationManager authenticationManager,
            ProfileRepository profileRepository,
            JwtService jwtService,
            RefreshTokenService refreshTokenService) {
        this.authenticationManager = authenticationManager;
        this.profileRepository = profileRepository;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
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

        refreshTokenService.createRefreshToken(profile.getId(), refreshToken);

        log.info("User logged in: {}", profile.getEmail());

        return new LoginResponse(
                accessToken,
                refreshToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds()
        );
    }

    @Transactional
    public RefreshTokenResponse refresh(RefreshTokenRequest request) {

        RefreshToken storedToken = refreshTokenService
                .validateRefreshToken(request.refreshToken());

        Profile profile = profileRepository.findById(storedToken.getProfileId())
                .orElseThrow(() ->
                        new InvalidRefreshTokenException("Invalid refresh token"));

        if (profile.getStatu() != status.ACTIVE) {
            throw new AuthenticationFailedException("Account is not active");
        }

        refreshTokenService.revoke(storedToken);

        String newAccessToken = jwtService.generateAccessToken(profile);
        String newRefreshToken = jwtService.generateRefreshToken(profile);

        refreshTokenService.createRefreshToken(profile.getId(), newRefreshToken);

        log.info("Refresh token rotated for user: {}", profile.getEmail());

        return new RefreshTokenResponse(
                newAccessToken,
                newRefreshToken,
                "Bearer",
                jwtService.getAccessTokenExpirationSeconds()
        );
    }

    @Transactional
    public void logout(RefreshTokenRequest request, String authenticatedEmail) {

        Profile profile = profileRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() ->
                        new AuthenticationFailedException("Authenticated user not found"));

        RefreshToken storedToken = refreshTokenService
                .validateRefreshToken(request.refreshToken());

        if (!storedToken.getProfileId().equals(profile.getId())) {
            throw new InvalidRefreshTokenException("Invalid refresh token");
        }

        refreshTokenService.revoke(storedToken);

        log.info("User logged out: {}", profile.getEmail());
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
