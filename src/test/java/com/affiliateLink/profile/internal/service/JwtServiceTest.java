package com.affiliateLink.profile.internal.service;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.entity.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET =
            "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=";

    private static final String OTHER_SECRET =
            "b3RoZXItc2VjcmV0LW90aGVyLXNlY3JldC1vdGhlci1zZWNyZXQ=";

    private final JwtService jwtService =
            new JwtService(SECRET, 900000, 604800000);

    private Profile profile() {
        Publisher publisher = new Publisher();
        publisher.setEmail("user@example.com");
        publisher.setRole(Role.PUBLISHER);
        return publisher;
    }

    private UserDetails userDetails() {
        return User.withUsername("user@example.com")
                .password("Password123")
                .roles("PUBLISHER")
                .build();
    }

    @Test
    void shouldGenerateValidAccessToken() {

        // When
        String token = jwtService.generateAccessToken(profile());

        // Then
        Claims claims = jwtService.parseClaims(token);

        assertThat(claims.getSubject()).isEqualTo("user@example.com");
        assertThat(claims.get("type", String.class))
                .isEqualTo(JwtService.ACCESS_TOKEN_TYPE);
        assertThat(claims.get("role", String.class))
                .isEqualTo("PUBLISHER");
        assertThat(claims.getExpiration()).isAfter(new Date());
        assertThat(jwtService.isTokenValid(token, userDetails())).isTrue();
    }

    @Test
    void shouldGenerateRefreshToken() {

        // When
        String token = jwtService.generateRefreshToken(profile());

        // Then
        assertThat(jwtService.extractTokenType(token))
                .isEqualTo(JwtService.REFRESH_TOKEN_TYPE);
    }

    @Test
    void shouldRejectExpiredToken() {

        // Given
        JwtService expiredJwtService =
                new JwtService(SECRET, -1000, -1000);

        String token = expiredJwtService.generateAccessToken(profile());

        // Then
        assertThat(expiredJwtService.isTokenValid(token, userDetails()))
                .isFalse();

        assertThatThrownBy(() -> expiredJwtService.parseClaims(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void shouldRejectTokenSignedWithAnotherSecret() {

        // Given
        JwtService otherJwtService =
                new JwtService(OTHER_SECRET, 900000, 604800000);

        String token = otherJwtService.generateAccessToken(profile());

        // Then
        assertThatThrownBy(() -> jwtService.parseClaims(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void shouldRejectTokenForAnotherUser() {

        // Given
        String token = jwtService.generateAccessToken(profile());

        UserDetails anotherUser = User.withUsername("other@example.com")
                .password("Password123")
                .roles("PUBLISHER")
                .build();

        // Then
        assertThat(jwtService.isTokenValid(token, anotherUser)).isFalse();
    }
}
