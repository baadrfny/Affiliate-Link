package com.affiliateLink;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.RefreshToken;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.RefreshTokenRepository;
import com.affiliateLink.profile.internal.service.RefreshTokenService;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthenticationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private RefreshTokenService refreshTokenService;

    private static final String PUBLISHERS_URL = "/api/publishers";
    private static final String LOGIN_URL = "/api/auth/login";
    private static final String REFRESH_URL = "/api/auth/refresh";
    private static final String LOGOUT_URL = "/api/auth/logout";
    private static final String PASSWORD = "Password123";

    private Long registerPublisher(String email) throws Exception {

        String request = """
                {
                    "firstName": "Ahmed",
                    "lastName": "Amrani",
                    "niche": "BEAUTY",
                    "email": "%s",
                    "password": "%s",
                    "bio": "Authentication test",
                    "country": "Morocco"
                }
                """.formatted(email, PASSWORD);

        String response = mockMvc.perform(
                        post(PUBLISHERS_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private void changeAccountStatus(Long profileId, status newStatus) {

        Profile profile = profileRepository.findById(profileId)
                .orElseThrow();

        profile.setStatu(newStatus);
        profileRepository.save(profile);
    }

    private String loginAndReadToken(String email, String field)
            throws Exception {

        String request = """
                {
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(email, PASSWORD);

        String response = mockMvc.perform(
                        post(LOGIN_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$." + field, String.class);
    }

    private String refreshRequest(String refreshToken) {
        return """
                {
                    "refreshToken": "%s"
                }
                """.formatted(refreshToken);
    }

    private RefreshToken storedRefreshToken(String rawToken) {
        return refreshTokenRepository
                .findByTokenHash(refreshTokenService.hashToken(rawToken))
                .orElseThrow();
    }

    @Test
    void shouldLoginAndAccessProtectedEndpointWithAccessToken()
            throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        // When
        String accessToken = loginAndReadToken(email, "accessToken");

        // Then
        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        // Missing token is rejected
        mockMvc.perform(get(PUBLISHERS_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message")
                        .value("Authentication required"));
    }

    @Test
    void shouldRejectInvalidToken() throws Exception {

        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid or expired token"));
    }

    @Test
    void shouldRejectRefreshTokenAsAccessToken() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String refreshToken = loginAndReadToken(email, "refreshToken");

        // Then
        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void shouldRejectLoginForPendingAccount() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        registerPublisher(email);

        String request = """
                {
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(email, PASSWORD);

        // When & Then
        mockMvc.perform(
                        post(LOGIN_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Account is not active"));
    }

    @Test
    void shouldRejectLoginWithWrongPassword() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String request = """
                {
                    "email": "%s",
                    "password": "WrongPassword"
                }
                """.formatted(email);

        // When & Then
        mockMvc.perform(
                        post(LOGIN_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid email or password"));
    }

    @Test
    void shouldRejectPreviouslyIssuedTokenWhenAccountIsSuspended()
            throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");

        // When
        changeAccountStatus(profileId, status.SUSPENDED);

        // Then
        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Account is not active"));
    }

    @Test
    void shouldRefreshAccessTokenAndRotateRefreshToken() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String oldAccessToken = loginAndReadToken(email, "accessToken");
        String oldRefreshToken = loginAndReadToken(email, "refreshToken");

        // When
        String response = mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(oldRefreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String newAccessToken = JsonPath.parse(response)
                .read("$.accessToken", String.class);
        String newRefreshToken = JsonPath.parse(response)
                .read("$.refreshToken", String.class);

        // Then
        assertThat(newAccessToken).isNotEqualTo(oldAccessToken);
        assertThat(newRefreshToken).isNotEqualTo(oldRefreshToken);

        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization", "Bearer " + newAccessToken))
                .andExpect(status().isOk());

        // The old refresh token has been rotated and cannot be reused
        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(oldRefreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Refresh token has been revoked"));

        // The new refresh token can be used
        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(newRefreshToken)))
                .andExpect(status().isOk());
    }

    @Test
    void shouldRejectRefreshForSuspendedAccount() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String refreshToken = loginAndReadToken(email, "refreshToken");

        changeAccountStatus(profileId, status.SUSPENDED);

        // When & Then
        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Account is not active"));
    }

    @Test
    void shouldRejectAccessTokenUsedAsRefreshToken() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");

        // When & Then
        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(accessToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid refresh token"));
    }

    @Test
    void shouldRejectInvalidRefreshToken() throws Exception {

        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest("invalid-token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid or expired refresh token"));
    }

    @Test
    void shouldLogoutAndRevokeRefreshToken() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");
        String refreshToken = loginAndReadToken(email, "refreshToken");

        // When
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isNoContent());

        // Then
        assertThat(storedRefreshToken(refreshToken).isRevoked()).isTrue();

        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Refresh token has been revoked"));
    }

    @Test
    void shouldRejectUnauthenticatedLogout() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String refreshToken = loginAndReadToken(email, "refreshToken");

        // When & Then
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Authentication required"));

        assertThat(storedRefreshToken(refreshToken).isRevoked()).isFalse();
    }

    @Test
    void shouldRejectInvalidRefreshTokenOnLogout() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");

        // When & Then
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest("invalid-token")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid or expired refresh token"));
    }

    @Test
    void shouldRejectAccessTokenAsLogoutRefreshToken() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");

        // When & Then
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(accessToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid refresh token"));
    }

    @Test
    void shouldRejectAlreadyRevokedRefreshTokenOnLogout() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");
        String refreshToken = loginAndReadToken(email, "refreshToken");

        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isNoContent());

        // When & Then
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Refresh token has been revoked"));
    }

    @Test
    void shouldRejectExpiredRefreshTokenOnLogout() throws Exception {

        // Given
        String email = UUID.randomUUID() + "@example.com";
        Long profileId = registerPublisher(email);
        changeAccountStatus(profileId, status.ACTIVE);

        String accessToken = loginAndReadToken(email, "accessToken");
        String refreshToken = loginAndReadToken(email, "refreshToken");

        RefreshToken storedToken = storedRefreshToken(refreshToken);
        storedToken.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        refreshTokenRepository.save(storedToken);

        // When & Then
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Refresh token has expired"));
    }

    @Test
    void shouldNotRevokeAnotherProfilesRefreshToken() throws Exception {

        // Given
        String ownerEmail = UUID.randomUUID() + "@example.com";
        Long ownerId = registerPublisher(ownerEmail);
        changeAccountStatus(ownerId, status.ACTIVE);
        String ownerAccessToken = loginAndReadToken(ownerEmail, "accessToken");

        String otherEmail = UUID.randomUUID() + "@example.com";
        Long otherId = registerPublisher(otherEmail);
        changeAccountStatus(otherId, status.ACTIVE);
        String otherRefreshToken = loginAndReadToken(otherEmail, "refreshToken");

        // When & Then
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization", "Bearer " + ownerAccessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(otherRefreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid refresh token"));

        assertThat(storedRefreshToken(otherRefreshToken).isRevoked()).isFalse();

        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshRequest(otherRefreshToken)))
                .andExpect(status().isOk());
    }
}
