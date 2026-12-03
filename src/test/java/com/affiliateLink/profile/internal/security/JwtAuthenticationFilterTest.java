package com.affiliateLink.profile.internal.security;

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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private UserDetailsService userDetailsService;

    @InjectMocks
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return request;
    }

    private Claims accessClaims() {
        Claims claims = mock(Claims.class);
        when(claims.get("type", String.class))
                .thenReturn(JwtService.ACCESS_TOKEN_TYPE);
        when(claims.getSubject()).thenReturn("user@example.com");
        return claims;
    }

    private UserDetails enabledUser() {
        return User.withUsername("user@example.com")
                .password("Password123")
                .roles("PUBLISHER")
                .build();
    }

    @Test
    void shouldAuthenticateValidAccessToken() throws Exception {

        // Given
        Claims claims = accessClaims();

        when(jwtService.parseClaims("token"))
                .thenReturn(claims);
        when(userDetailsService.loadUserByUsername("user@example.com"))
                .thenReturn(enabledUser());

        // When
        jwtAuthenticationFilter.doFilter(
                requestWithToken("token"),
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo("user@example.com");
    }

    @Test
    void shouldNotAuthenticateRefreshToken() throws Exception {

        // Given
        Claims claims = mock(Claims.class);
        when(claims.get("type", String.class))
                .thenReturn(JwtService.REFRESH_TOKEN_TYPE);
        when(jwtService.parseClaims("refresh-token"))
                .thenReturn(claims);

        MockHttpServletRequest request = requestWithToken("refresh-token");

        // When
        jwtAuthenticationFilter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Invalid or expired token");
    }

    @Test
    void shouldNotAuthenticateInvalidToken() throws Exception {

        // Given
        when(jwtService.parseClaims("invalid-token"))
                .thenThrow(new JwtException("Invalid token"));

        MockHttpServletRequest request = requestWithToken("invalid-token");

        // When
        jwtAuthenticationFilter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Invalid or expired token");
    }

    @Test
    void shouldNotAuthenticateExpiredToken() throws Exception {

        // Given
        when(jwtService.parseClaims("expired-token"))
                .thenThrow(new ExpiredJwtException(null, null, "Expired token"));

        MockHttpServletRequest request = requestWithToken("expired-token");

        // When
        jwtAuthenticationFilter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Invalid or expired token");
    }

    @Test
    void shouldNotAuthenticateSuspendedAccount() throws Exception {

        // Given
        UserDetails disabledUser = User.withUsername("user@example.com")
                .password("Password123")
                .roles("PUBLISHER")
                .disabled(true)
                .build();

        Claims claims = accessClaims();

        when(jwtService.parseClaims("token"))
                .thenReturn(claims);
        when(userDetailsService.loadUserByUsername("user@example.com"))
                .thenReturn(disabledUser);

        MockHttpServletRequest request = requestWithToken("token");

        // When
        jwtAuthenticationFilter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Account is not active");
    }

    @Test
    void shouldNotAuthenticateDeletedUser() throws Exception {

        // Given
        Claims claims = accessClaims();

        when(jwtService.parseClaims("token"))
                .thenReturn(claims);
        when(userDetailsService.loadUserByUsername("user@example.com"))
                .thenThrow(new UsernameNotFoundException("User not found"));

        MockHttpServletRequest request = requestWithToken("token");

        // When
        jwtAuthenticationFilter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isEqualTo("Invalid or expired token");
    }

    @Test
    void shouldIgnoreRequestWithoutBearerToken() throws Exception {

        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();

        // When
        jwtAuthenticationFilter.doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        // Then
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .isNull();
        assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
                .isNull();
    }
}
