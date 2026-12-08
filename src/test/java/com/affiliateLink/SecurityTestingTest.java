package com.affiliateLink;

import com.affiliateLink.profile.internal.config.SecurityConfig;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.entity.enums.Role;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.security.JwtAuthenticationFilter;
import com.affiliateLink.profile.internal.service.CustomUserDetailsService;
import com.affiliateLink.profile.internal.service.JwtService;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityTestingTest {

    private static final String SECRET =
            "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=";

    private static final String EMAIL = "security@example.com";
    private static final String RAW_PASSWORD = "Password123";
    private static final String ENCODED_PASSWORD = "encoded-password";

    @Mock
    private ProfileRepository profileRepository;

    @InjectMocks
    private CustomUserDetailsService customUserDetailsService;

    private final JwtService jwtService =
            new JwtService(SECRET, 900_000L, 604_800_000L);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private Profile profile(status accountStatus, Role role) {

        Publisher publisher = new Publisher();
        publisher.setEmail(EMAIL);
        publisher.setPassword(ENCODED_PASSWORD);
        publisher.setRole(role);
        publisher.setStatu(accountStatus);
        return publisher;
    }

    private UserDetails userDetails() {

        return User.withUsername(EMAIL)
                .password(ENCODED_PASSWORD)
                .roles(Role.ADVERTISER.name())
                .build();
    }

    // ==========================================
    // PASSWORD HASHING
    // ==========================================

    @Test
    void shouldHashPasswordsWithSaltedBcrypt() {

        // Given
        PasswordEncoder passwordEncoder = new SecurityConfig().passwordEncoder();

        // When
        String firstHash = passwordEncoder.encode(RAW_PASSWORD);
        String secondHash = passwordEncoder.encode(RAW_PASSWORD);

        // Then: the clear password is never stored and every hash is salted
        assertThat(firstHash)
                .isNotEqualTo(RAW_PASSWORD)
                .startsWith("$2");
        assertThat(secondHash).isNotEqualTo(firstHash);

        assertThat(passwordEncoder.matches(RAW_PASSWORD, firstHash)).isTrue();
        assertThat(passwordEncoder.matches("WrongPassword", firstHash)).isFalse();
    }

    // ==========================================
    // JWT GENERATION AND VALIDATION
    // ==========================================

    @Test
    void shouldGenerateAndValidateAccessToken() {

        // Given
        Profile advertiser = profile(status.ACTIVE, Role.ADVERTISER);

        // When
        String token = jwtService.generateAccessToken(advertiser);
        Claims claims = jwtService.parseClaims(token);

        // Then
        assertThat(claims.getSubject()).isEqualTo(EMAIL);
        assertThat(claims.get("type", String.class))
                .isEqualTo(JwtService.ACCESS_TOKEN_TYPE);
        assertThat(claims.get("role", String.class))
                .isEqualTo(Role.ADVERTISER.name());
        assertThat(claims.getExpiration()).isAfter(new Date());
        assertThat(jwtService.isTokenValid(token, userDetails())).isTrue();
    }

    @Test
    void shouldRejectTamperedAccessToken() {

        // Given
        String token = jwtService
                .generateAccessToken(profile(status.ACTIVE, Role.ADVERTISER));

        String[] parts = token.split("\\.");
        char firstSignatureChar = parts[2].charAt(0);
        parts[2] = (firstSignatureChar == 'A' ? 'B' : 'A')
                + parts[2].substring(1);
        String tamperedToken = String.join(".", parts);

        // Then
        assertThat(tamperedToken).isNotEqualTo(token);
        assertThat(jwtService.isTokenValid(tamperedToken, userDetails())).isFalse();
        assertThatThrownBy(() -> jwtService.parseClaims(tamperedToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void shouldRejectExpiredAccessToken() {

        // Given
        JwtService expiredJwtService =
                new JwtService(SECRET, -1_000L, -1_000L);

        String token = expiredJwtService
                .generateAccessToken(profile(status.ACTIVE, Role.ADVERTISER));

        // Then
        assertThat(expiredJwtService.isTokenValid(token, userDetails())).isFalse();
        assertThatThrownBy(() -> expiredJwtService.parseClaims(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    // ==========================================
    // INACTIVE ACCOUNTS
    // ==========================================

    @Test
    void shouldDisableSuspendedAccount() {

        // Given
        when(profileRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(
                        profile(status.SUSPENDED, Role.PUBLISHER)));

        // When
        UserDetails userDetails =
                customUserDetailsService.loadUserByUsername(EMAIL);

        // Then
        assertThat(userDetails.isEnabled()).isFalse();
        assertThat(userDetails.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_PUBLISHER");
    }

    // ==========================================
    // ESSENTIAL AUTHENTICATION
    // ==========================================

    @Test
    void shouldAuthenticateRequestWithValidAccessToken() throws Exception {

        // Given
        Profile advertiser = profile(status.ACTIVE, Role.ADVERTISER);

        when(profileRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(advertiser));

        String token = jwtService.generateAccessToken(advertiser);

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, customUserDetailsService
        );

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);

        // When
        filter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        assertThat(authentication).isNotNull();
        assertThat(authentication.getName()).isEqualTo(EMAIL);
        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_ADVERTISER");
    }
}
