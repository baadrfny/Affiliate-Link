package com.affiliateLink;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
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

import java.util.UUID;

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

    private static final String PUBLISHERS_URL = "/api/publishers";
    private static final String LOGIN_URL = "/api/auth/login";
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
}
