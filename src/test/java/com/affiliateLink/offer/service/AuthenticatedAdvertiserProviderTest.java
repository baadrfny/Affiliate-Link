package com.affiliateLink.offer.service;

import com.affiliateLink.profile.api.ProfileApi;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticatedAdvertiserProviderTest {

    @Mock
    private ProfileApi profileApi;

    @InjectMocks
    private AuthenticatedAdvertiserProvider authenticatedAdvertiserProvider;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        email,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))
                )
        );
    }

    @Test
    void shouldRejectMissingAuthentication() {

        assertThatThrownBy(() ->
                authenticatedAdvertiserProvider.currentAdvertiserId())
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldRejectAnonymousAuthentication() {

        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken(
                        "anonymous-key",
                        "anonymousUser",
                        List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))
                )
        );

        assertThatThrownBy(() ->
                authenticatedAdvertiserProvider.currentAdvertiserId())
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldResolveAdvertiserIdFromAuthenticatedEmail() {

        authenticateAs("advertiser@example.com");

        when(profileApi.findAdvertiserIdByEmail("advertiser@example.com"))
                .thenReturn(Optional.of(7L));

        assertThat(authenticatedAdvertiserProvider.currentAdvertiserId())
                .isEqualTo(7L);
    }

    @Test
    void shouldRejectUnknownAdvertiser() {

        authenticateAs("unknown@example.com");

        when(profileApi.findAdvertiserIdByEmail("unknown@example.com"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                authenticatedAdvertiserProvider.currentAdvertiserId())
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldAllowOwnershipForOwner() {

        authenticateAs("advertiser@example.com");

        when(profileApi.findAdvertiserIdByEmail("advertiser@example.com"))
                .thenReturn(Optional.of(7L));

        assertThatCode(() ->
                authenticatedAdvertiserProvider.checkOwnership(7L))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectOwnershipForAnotherAdvertiser() {

        authenticateAs("advertiser@example.com");

        when(profileApi.findAdvertiserIdByEmail("advertiser@example.com"))
                .thenReturn(Optional.of(7L));

        assertThatThrownBy(() ->
                authenticatedAdvertiserProvider.checkOwnership(8L))
                .isInstanceOf(AccessDeniedException.class);
    }
}
