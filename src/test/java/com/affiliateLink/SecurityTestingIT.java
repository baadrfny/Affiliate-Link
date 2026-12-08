package com.affiliateLink;

import com.affiliateLink.offer.repository.OfferRepository;
import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.entity.enums.Role;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SecurityTestingIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    private static final String PUBLISHERS_URL = "/api/publishers";
    private static final String ADVERTISERS_URL = "/api/advertisers";
    private static final String OFFERS_URL = "/api/offres";
    private static final String LOGIN_URL = "/api/auth/login";
    private static final String REFRESH_URL = "/api/auth/refresh";
    private static final String LOGOUT_URL = "/api/auth/logout";
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private OfferRepository offerRepository;

    private record Tokens(String accessToken, String refreshToken) {
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    private Long registerPublisher(String email) throws Exception {

        String request = """
                {
                    "firstName": "Ahmed",
                    "lastName": "Amrani",
                    "niche": "BEAUTY",
                    "email": "%s",
                    "password": "%s",
                    "bio": "Security test",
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

    private Long registerAdvertiser(String email) throws Exception {

        String request = """
                {
                    "companyName": "Security Company",
                    "sector": "Technology",
                    "email": "%s",
                    "password": "%s",
                    "website": "https://example.com"
                }
                """.formatted(email, PASSWORD);

        String response = mockMvc.perform(
                        post(ADVERTISERS_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private void activate(Long profileId) {

        Profile profile = profileRepository.findById(profileId).orElseThrow();
        profile.setStatu(status.ACTIVE);
        profileRepository.save(profile);
    }

    private void promoteToAdmin(String email) {

        Profile profile = profileRepository.findByEmail(email).orElseThrow();
        profile.setRole(Role.ADMIN);
        profile.setStatu(status.ACTIVE);
        profileRepository.save(profile);
    }

    private Tokens login(String email) throws Exception {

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
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return new Tokens(
                JsonPath.parse(response).read("$.accessToken", String.class),
                JsonPath.parse(response).read("$.refreshToken", String.class)
        );
    }

    private Tokens loginAsPublisher() throws Exception {

        String email = uniqueEmail();
        activate(registerPublisher(email));
        return login(email);
    }

    private Tokens loginAsAdvertiser() throws Exception {

        String email = uniqueEmail();
        activate(registerAdvertiser(email));
        return login(email);
    }

    private Tokens loginAsAdmin() throws Exception {

        String email = uniqueEmail();
        registerPublisher(email);
        promoteToAdmin(email);
        return login(email);
    }

    private String refreshBody(String refreshToken) {
        return """
                {
                    "refreshToken": "%s"
                }
                """.formatted(refreshToken);
    }

    private String statusBody(String newStatus) {
        return """
                {
                    "newStatus": "%s"
                }
                """.formatted(newStatus);
    }

    private String offerBody(Long advertiserId, String title) {
        return """
                {
                    "advertiserId": %d,
                    "title": "%s",
                    "description": "Security testing offer",
                    "landingUrl": "https://example.com/offer",
                    "niche": "TECH",
                    "tags": ["security"]
                }
                """.formatted(advertiserId, title);
    }

    private String updateOfferBody(String title) {
        return """
                {
                    "title": "%s",
                    "description": "Updated offer",
                    "landingUrl": "https://example.com/updated",
                    "niche": "GAMING",
                    "tags": ["updated"]
                }
                """.formatted(title);
    }

    private Long createOffer(String accessToken, String title) throws Exception {

        String response = mockMvc.perform(
                        post(OFFERS_URL)
                                .header("Authorization", "Bearer " + accessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(offerBody(1L, title)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    // ==========================================
    // REGISTRATION
    // ==========================================

    @Test
    void shouldRegisterAccountWithHashedPassword() throws Exception {

        // When
        Long publisherId = registerPublisher(uniqueEmail());

        // Then
        Profile stored = profileRepository.findById(publisherId).orElseThrow();

        assertThat(stored.getPassword())
                .isNotEqualTo(PASSWORD)
                .startsWith("$2");
        assertThat(stored.getRole()).isEqualTo(Role.PUBLISHER);
        assertThat(stored.getStatu()).isEqualTo(status.PENDING);
    }

    // ==========================================
    // LOGIN, REFRESH, LOGOUT / REVOCATION
    // ==========================================

    @Test
    void shouldLoginRefreshRotateAndLogoutRevoke() throws Exception {

        // Given
        String email = uniqueEmail();
        activate(registerPublisher(email));

        // When: login issues a usable access token and a refresh token
        Tokens initial = login(email);

        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization",
                                        "Bearer " + initial.accessToken()))
                .andExpect(status().isOk());

        // Refresh rotates the refresh token
        String refreshResponse = mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshBody(initial.refreshToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Tokens rotated = new Tokens(
                JsonPath.parse(refreshResponse)
                        .read("$.accessToken", String.class),
                JsonPath.parse(refreshResponse)
                        .read("$.refreshToken", String.class)
        );

        assertThat(rotated.refreshToken())
                .isNotEqualTo(initial.refreshToken());

        // The rotated-out token is revoked
        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshBody(initial.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Refresh token has been revoked"));

        // Logout revokes the current refresh token
        mockMvc.perform(
                        post(LOGOUT_URL)
                                .header("Authorization",
                                        "Bearer " + rotated.accessToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshBody(rotated.refreshToken())))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        post(REFRESH_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(refreshBody(rotated.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Refresh token has been revoked"));
    }

    // ==========================================
    // HTTP 401
    // ==========================================

    @Test
    void shouldReturn401ForMissingOrInvalidToken() throws Exception {

        // Missing token
        mockMvc.perform(get(PUBLISHERS_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message")
                        .value("Authentication required"));

        // Invalid token
        mockMvc.perform(
                        get(PUBLISHERS_URL)
                                .header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message")
                        .value("Invalid or expired token"));
    }

    // ==========================================
    // ROLE-BASED AUTHORIZATION (HTTP 403)
    // ==========================================

    @Test
    void shouldEnforceRoleBasedAuthorization() throws Exception {

        // Publisher cannot use an advertiser-only endpoint
        Tokens publisher = loginAsPublisher();

        mockMvc.perform(
                        post(OFFERS_URL)
                                .header("Authorization",
                                        "Bearer " + publisher.accessToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(offerBody(1L, "Forbidden Offer")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path").value(OFFERS_URL));

        // Advertiser cannot use an admin-only endpoint
        Long targetId = registerPublisher(uniqueEmail());
        Tokens advertiser = loginAsAdvertiser();

        mockMvc.perform(
                        patch("/api/profiles/{id}/status", targetId)
                                .header("Authorization",
                                        "Bearer " + advertiser.accessToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(statusBody("ACTIVE")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // Admin can
        Tokens admin = loginAsAdmin();

        mockMvc.perform(
                        patch("/api/profiles/{id}/status", targetId)
                                .header("Authorization",
                                        "Bearer " + admin.accessToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(statusBody("ACTIVE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(targetId))
                .andExpect(jsonPath("$.statu").value("ACTIVE"));
    }

    // ==========================================
    // DATA OWNERSHIP AUTHORIZATION
    // ==========================================

    @Test
    void shouldEnforceOfferOwnership() throws Exception {

        // Given: two distinct advertisers
        Tokens owner = loginAsAdvertiser();
        Tokens attacker = loginAsAdvertiser();

        Long offerId = createOffer(owner.accessToken(), "Owner Offer");

        // When: another advertiser tries to update the offer
        mockMvc.perform(
                        put("/api/offres/{id}", offerId)
                                .header("Authorization",
                                        "Bearer " + attacker.accessToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateOfferBody("Hijacked Offer")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path")
                        .value("/api/offres/" + offerId));

        // Then: the offer is unchanged
        assertThat(offerRepository.findById(offerId).orElseThrow().getTitle())
                .isEqualTo("Owner Offer");
    }
}
