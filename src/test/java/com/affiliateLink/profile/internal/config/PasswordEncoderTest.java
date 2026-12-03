package com.affiliateLink.profile.internal.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordEncoderTest {

    private final PasswordEncoder passwordEncoder =
            new SecurityConfig().passwordEncoder();

    @Test
    void shouldEncodePassword() {

        String password = "Password123";

        String encoded = passwordEncoder.encode(password);

        assertThat(encoded).isNotEqualTo(password);

        assertThat(passwordEncoder.matches(password, encoded))
                .isTrue();
    }

    @Test
    void shouldRejectIncorrectPassword() {

        String encoded = passwordEncoder.encode("Password123");

        assertThat(passwordEncoder.matches("WrongPassword", encoded))
                .isFalse();
    }
}