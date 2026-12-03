package com.affiliateLink.profile.internal.service;

import com.affiliateLink.common.EmailAlreadyExistsException;
import com.affiliateLink.profile.internal.dto.AdvertiserRequest;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.enums.Role;
import com.affiliateLink.profile.internal.repository.AdvertiserRepository;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.mapper.AdvertiserMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdvertiserServiceTest {

    @Mock
    private AdvertiserRepository advertiserRepository;

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private AdvertiserMapper advertiserMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AdvertiserService advertiserService;

    @Test
    void shouldRejectDuplicateEmail() {

        // Given
        AdvertiserRequest request = mock(AdvertiserRequest.class);

        when(request.email()).thenReturn("test@example.com");

        when(profileRepository.existsByEmail("test@example.com"))
                .thenReturn(true);

        // When & Then
        assertThatThrownBy(() -> advertiserService.createAdvertiser(request))
                .isInstanceOf(EmailAlreadyExistsException.class);

        verify(advertiserRepository, never()).save(any());
    }

    @Test
    void shouldCreateAdvertiserWithEncodedPasswordAndCorrectRole() {

        // Given
        AdvertiserRequest request = mock(AdvertiserRequest.class);
        Advertiser advertiser = new Advertiser();

        when(request.email()).thenReturn("test@example.com");
        when(request.password()).thenReturn("Password123");

        when(profileRepository.existsByEmail("test@example.com"))
                .thenReturn(false);

        when(advertiserMapper.toEntity(request))
                .thenReturn(advertiser);

        when(passwordEncoder.encode("Password123"))
                .thenReturn("hashedPassword");

        when(advertiserRepository.save(advertiser))
                .thenAnswer(invocation -> {

                    Advertiser saved = invocation.getArgument(0);

                    assertThat(saved.getPassword())
                            .isEqualTo("hashedPassword");

                    assertThat(saved.getRole())
                            .isEqualTo(Role.ADVERTISER);

                    return saved;
                });

        // When
        advertiserService.createAdvertiser(request);

        // Then
        verify(passwordEncoder).encode("Password123");
        verify(advertiserRepository).save(advertiser);
    }
}