package com.affiliateLink.profile.internal.service;

import com.affiliateLink.common.AuthenticationFailedException;
import com.affiliateLink.common.InvalidRefreshTokenException;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.LoginResponse;
import com.affiliateLink.profile.internal.dto.RefreshTokenRequest;
import com.affiliateLink.profile.internal.dto.RefreshTokenResponse;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.entity.enums.Role;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private AuthenticationService authenticationService;

    private final LoginRequest request =
            new LoginRequest("user@example.com", "Password123");

    private Profile profile(status accountStatus) {
        Publisher publisher = new Publisher();
        publisher.setEmail("user@example.com");
        publisher.setPassword("encoded-password");
        publisher.setRole(Role.PUBLISHER);
        publisher.setStatu(accountStatus);
        return publisher;
    }

    private RefreshToken storedRefreshToken() {
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setProfileId(1L);
        refreshToken.setTokenHash("hashed-refresh-token");
        refreshToken.setExpiresAt(LocalDateTime.now().plusDays(1));
        return refreshToken;
    }

    @Test
    void shouldReturnTokensWhenCredentialsAreValid() {

        // Given
        Profile profile = profile(status.ACTIVE);

        when(authenticationManager.authenticate(any()))
                .thenReturn(null);
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile));
        when(jwtService.generateAccessToken(profile))
                .thenReturn("access-token");
        when(jwtService.generateRefreshToken(profile))
                .thenReturn("refresh-token");
        when(jwtService.getAccessTokenExpirationSeconds())
                .thenReturn(900L);

        // When
        LoginResponse response = authenticationService.login(request);

        // Then
        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900L);

        verify(refreshTokenService)
                .createRefreshToken(profile.getId(), "refresh-token");
    }

    @Test
    void shouldRejectInvalidCredentials() {

        // Given
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        // When & Then
        assertThatThrownBy(() -> authenticationService.login(request))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void shouldRejectPendingAccount() {

        // Given
        when(authenticationManager.authenticate(any()))
                .thenThrow(new DisabledException("Disabled"));

        // When & Then
        assertThatThrownBy(() -> authenticationService.login(request))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Account is not active");
    }

    @Test
    void shouldRejectSuspendedAccount() {

        // Given
        Profile profile = profile(status.SUSPENDED);

        when(authenticationManager.authenticate(any()))
                .thenReturn(null);
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile));

        // When & Then
        assertThatThrownBy(() -> authenticationService.login(request))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Account is not active");
    }

    @Test
    void shouldRejectLegacyAccountWithoutPassword() {

        // Given
        Profile profile = profile(status.ACTIVE);
        profile.setPassword(null);

        when(authenticationManager.authenticate(any()))
                .thenReturn(null);
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile));

        // When & Then
        assertThatThrownBy(() -> authenticationService.login(request))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("This account cannot log in because it has no password");
    }

    @Test
    void shouldRejectUnknownUser() {

        // Given
        when(authenticationManager.authenticate(any()))
                .thenReturn(null);
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> authenticationService.login(request))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void shouldRotateRefreshTokenAndReturnNewTokens() {

        // Given
        RefreshToken storedToken = storedRefreshToken();
        Profile profile = profile(status.ACTIVE);

        when(refreshTokenService.validateRefreshToken("old-refresh-token"))
                .thenReturn(storedToken);
        when(profileRepository.findById(1L))
                .thenReturn(Optional.of(profile));
        when(jwtService.generateAccessToken(profile))
                .thenReturn("new-access-token");
        when(jwtService.generateRefreshToken(profile))
                .thenReturn("new-refresh-token");
        when(jwtService.getAccessTokenExpirationSeconds())
                .thenReturn(900L);

        // When
        RefreshTokenResponse response = authenticationService.refresh(
                new RefreshTokenRequest("old-refresh-token")
        );

        // Then
        assertThat(response.accessToken()).isEqualTo("new-access-token");
        assertThat(response.refreshToken()).isEqualTo("new-refresh-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900L);

        verify(refreshTokenService).revoke(storedToken);
        verify(refreshTokenService)
                .createRefreshToken(profile.getId(), "new-refresh-token");
    }

    @Test
    void shouldRejectRefreshForInactiveAccount() {

        // Given
        RefreshToken storedToken = storedRefreshToken();
        Profile profile = profile(status.SUSPENDED);

        when(refreshTokenService.validateRefreshToken("old-refresh-token"))
                .thenReturn(storedToken);
        when(profileRepository.findById(1L))
                .thenReturn(Optional.of(profile));

        // When & Then
        assertThatThrownBy(() ->
                authenticationService.refresh(
                        new RefreshTokenRequest("old-refresh-token")))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Account is not active");

        verify(refreshTokenService, never()).revoke(any());
    }

    @Test
    void shouldRejectRefreshWhenProfileNoLongerExists() {

        // Given
        when(refreshTokenService.validateRefreshToken("old-refresh-token"))
                .thenReturn(storedRefreshToken());
        when(profileRepository.findById(1L))
                .thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() ->
                authenticationService.refresh(
                        new RefreshTokenRequest("old-refresh-token")))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token");
    }

    @Test
    void shouldRejectInvalidRefreshToken() {

        // Given
        when(refreshTokenService.validateRefreshToken("invalid-token"))
                .thenThrow(new InvalidRefreshTokenException(
                        "Invalid refresh token"
                ));

        // When & Then
        assertThatThrownBy(() ->
                authenticationService.refresh(
                        new RefreshTokenRequest("invalid-token")))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token");
    }

    @Test
    void shouldRevokeRefreshTokenOwnedByAuthenticatedUser() {

        // Given
        Profile profile = mock(Profile.class);
        when(profile.getId()).thenReturn(1L);

        RefreshToken storedToken = storedRefreshToken();

        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile));
        when(refreshTokenService.validateRefreshToken("refresh-token"))
                .thenReturn(storedToken);

        // When
        authenticationService.logout(
                new RefreshTokenRequest("refresh-token"),
                "user@example.com"
        );

        // Then
        verify(refreshTokenService).revoke(storedToken);
    }

    @Test
    void shouldRejectLogoutForRefreshTokenOwnedByAnotherProfile() {

        // Given
        Profile profile = mock(Profile.class);
        when(profile.getId()).thenReturn(2L);

        RefreshToken storedToken = storedRefreshToken();

        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile));
        when(refreshTokenService.validateRefreshToken("refresh-token"))
                .thenReturn(storedToken);

        // When & Then
        assertThatThrownBy(() ->
                authenticationService.logout(
                        new RefreshTokenRequest("refresh-token"),
                        "user@example.com"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token");

        verify(refreshTokenService, never()).revoke(any());
    }

    @Test
    void shouldRejectLogoutWhenAuthenticatedProfileDoesNotExist() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() ->
                authenticationService.logout(
                        new RefreshTokenRequest("refresh-token"),
                        "user@example.com"))
                .isInstanceOf(AuthenticationFailedException.class)
                .hasMessage("Authenticated user not found");

        verify(refreshTokenService, never()).validateRefreshToken(any());
    }

    @Test
    void shouldRejectInvalidRefreshTokenOnLogout() {

        // Given
        Profile profile = mock(Profile.class);

        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile));
        when(refreshTokenService.validateRefreshToken("invalid-token"))
                .thenThrow(new InvalidRefreshTokenException(
                        "Invalid refresh token"
                ));

        // When & Then
        assertThatThrownBy(() ->
                authenticationService.logout(
                        new RefreshTokenRequest("invalid-token"),
                        "user@example.com"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token");

        verify(refreshTokenService, never()).revoke(any());
    }
}
