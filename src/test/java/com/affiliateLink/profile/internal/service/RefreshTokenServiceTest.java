package com.affiliateLink.profile.internal.service;

import com.affiliateLink.common.InvalidRefreshTokenException;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private RefreshTokenService refreshTokenService;

    private Claims refreshClaims() {
        Claims claims = mock(Claims.class);
        when(claims.get("type", String.class))
                .thenReturn(JwtService.REFRESH_TOKEN_TYPE);
        return claims;
    }

    private RefreshToken storedToken() {
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setProfileId(1L);
        refreshToken.setTokenHash("hash");
        refreshToken.setExpiresAt(LocalDateTime.now().plusDays(1));
        refreshToken.setRevoked(false);
        return refreshToken;
    }

    @Test
    void shouldStoreOnlyTheHashOfTheRefreshToken() {

        // Given
        when(jwtService.getRefreshTokenExpiration())
                .thenReturn(604800000L);
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // When
        RefreshToken saved = refreshTokenService
                .createRefreshToken(1L, "raw-refresh-token");

        // Then
        assertThat(saved.getTokenHash())
                .isNotEqualTo("raw-refresh-token")
                .hasSize(64);
        assertThat(saved.getProfileId()).isEqualTo(1L);
        assertThat(saved.getExpiresAt()).isAfter(LocalDateTime.now());
        assertThat(saved.isRevoked()).isFalse();
    }

    @Test
    void shouldHashTokenDeterministically() {

        String firstHash = refreshTokenService.hashToken("token");
        String secondHash = refreshTokenService.hashToken("token");

        assertThat(firstHash).isEqualTo(secondHash).hasSize(64);
    }

    @Test
    void shouldAcceptValidRefreshToken() {

        // Given
        RefreshToken storedToken = storedToken();
        String hash = refreshTokenService.hashToken("raw-refresh-token");

        Claims claims = refreshClaims();

        when(jwtService.parseClaims("raw-refresh-token"))
                .thenReturn(claims);
        when(refreshTokenRepository.findByTokenHash(hash))
                .thenReturn(Optional.of(storedToken));

        // When
        RefreshToken result =
                refreshTokenService.validateRefreshToken("raw-refresh-token");

        // Then
        assertThat(result).isSameAs(storedToken);
    }

    @Test
    void shouldRejectInvalidJwt() {

        when(jwtService.parseClaims("invalid"))
                .thenThrow(new JwtException("Invalid token"));

        assertThatThrownBy(() ->
                refreshTokenService.validateRefreshToken("invalid"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid or expired refresh token");
    }

    @Test
    void shouldRejectAccessToken() {

        // Given
        Claims claims = mock(Claims.class);
        when(claims.get("type", String.class))
                .thenReturn(JwtService.ACCESS_TOKEN_TYPE);
        when(jwtService.parseClaims("access-token"))
                .thenReturn(claims);

        // When & Then
        assertThatThrownBy(() ->
                refreshTokenService.validateRefreshToken("access-token"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token");
    }

    @Test
    void shouldRejectUnknownRefreshToken() {

        // Given
        String hash = refreshTokenService.hashToken("unknown-token");

        Claims claims = refreshClaims();

        when(jwtService.parseClaims("unknown-token"))
                .thenReturn(claims);
        when(refreshTokenRepository.findByTokenHash(hash))
                .thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() ->
                refreshTokenService.validateRefreshToken("unknown-token"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token");
    }

    @Test
    void shouldRejectRevokedRefreshToken() {

        // Given
        RefreshToken storedToken = storedToken();
        storedToken.setRevoked(true);
        String hash = refreshTokenService.hashToken("revoked-token");

        Claims claims = refreshClaims();

        when(jwtService.parseClaims("revoked-token"))
                .thenReturn(claims);
        when(refreshTokenRepository.findByTokenHash(hash))
                .thenReturn(Optional.of(storedToken));

        // When & Then
        assertThatThrownBy(() ->
                refreshTokenService.validateRefreshToken("revoked-token"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Refresh token has been revoked");
    }

    @Test
    void shouldRejectExpiredStoredRefreshToken() {

        // Given
        RefreshToken storedToken = storedToken();
        storedToken.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        String hash = refreshTokenService.hashToken("expired-token");

        Claims claims = refreshClaims();

        when(jwtService.parseClaims("expired-token"))
                .thenReturn(claims);
        when(refreshTokenRepository.findByTokenHash(hash))
                .thenReturn(Optional.of(storedToken));

        // When & Then
        assertThatThrownBy(() ->
                refreshTokenService.validateRefreshToken("expired-token"))
                .isInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Refresh token has expired");
    }

    @Test
    void shouldRevokeRefreshToken() {

        // Given
        RefreshToken storedToken = storedToken();

        // When
        refreshTokenService.revoke(storedToken);

        // Then
        assertThat(storedToken.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(storedToken);
    }
}
