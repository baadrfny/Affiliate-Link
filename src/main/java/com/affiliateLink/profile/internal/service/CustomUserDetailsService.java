package com.affiliateLink.profile.internal.service;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.repository.ProfileRepository;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final ProfileRepository profileRepository;

    public CustomUserDetailsService(ProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {

        Profile profile = profileRepository.findByEmail(email)
                .orElseThrow(() ->
                        new UsernameNotFoundException("User not found"));

        if (profile.getPassword() == null) {
            throw new UsernameNotFoundException("User credentials unavailable");
        }

        return User.builder()
                .username(profile.getEmail())
                .password(profile.getPassword())
                .roles(profile.getRole().name())
                .disabled(profile.getStatu() != status.ACTIVE)
                .build();
    }
}