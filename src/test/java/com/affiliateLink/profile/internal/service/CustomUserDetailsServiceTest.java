package com.affiliateLink.profile.internal.service;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.entity.enums.Role;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private ProfileRepository profileRepository;

    @InjectMocks
    private CustomUserDetailsService customUserDetailsService;

    private Profile profile(String password, status accountStatus) {
        return profile(password, accountStatus, Role.PUBLISHER);
    }

    private Profile profile(String password, status accountStatus, Role role) {
        Publisher publisher = new Publisher();
        publisher.setEmail("user@example.com");
        publisher.setPassword(password);
        publisher.setRole(role);
        publisher.setStatu(accountStatus);
        return publisher;
    }

    @Test
    void shouldLoadActiveUser() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile("encoded-password", status.ACTIVE)));

        // When
        UserDetails userDetails =
                customUserDetailsService.loadUserByUsername("user@example.com");

        // Then
        assertThat(userDetails.getUsername()).isEqualTo("user@example.com");
        assertThat(userDetails.getPassword()).isEqualTo("encoded-password");
        assertThat(userDetails.isEnabled()).isTrue();
        assertThat(userDetails.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_PUBLISHER");
    }

    @Test
    void shouldMapAdminRoleToRoleAdminAuthority() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(
                        profile("encoded-password", status.ACTIVE, Role.ADMIN)));

        // When
        UserDetails userDetails =
                customUserDetailsService.loadUserByUsername("user@example.com");

        // Then
        assertThat(userDetails.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_ADMIN");
    }

    @Test
    void shouldMapAdvertiserRoleToRoleAdvertiserAuthority() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(
                        profile("encoded-password", status.ACTIVE, Role.ADVERTISER)));

        // When
        UserDetails userDetails =
                customUserDetailsService.loadUserByUsername("user@example.com");

        // Then
        assertThat(userDetails.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_ADVERTISER");
    }

    @Test
    void shouldMapPublisherRoleToRolePublisherAuthority() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(
                        profile("encoded-password", status.ACTIVE, Role.PUBLISHER)));

        // When
        UserDetails userDetails =
                customUserDetailsService.loadUserByUsername("user@example.com");

        // Then
        assertThat(userDetails.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_PUBLISHER");
    }

    @Test
    void shouldDisablePendingUser() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile("encoded-password", status.PENDING)));

        // When
        UserDetails userDetails =
                customUserDetailsService.loadUserByUsername("user@example.com");

        // Then
        assertThat(userDetails.isEnabled()).isFalse();
    }

    @Test
    void shouldRejectUnknownUser() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() ->
                customUserDetailsService.loadUserByUsername("user@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void shouldRejectUserWithoutPassword() {

        // Given
        when(profileRepository.findByEmail("user@example.com"))
                .thenReturn(Optional.of(profile(null, status.ACTIVE)));

        // When & Then
        assertThatThrownBy(() ->
                customUserDetailsService.loadUserByUsername("user@example.com"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
