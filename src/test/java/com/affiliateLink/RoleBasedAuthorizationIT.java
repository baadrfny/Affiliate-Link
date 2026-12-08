package com.affiliateLink;

import com.affiliateLink.profile.internal.entity.Profile;
import com.affiliateLink.profile.internal.entity.enumStatus.Niche;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.entity.enums.Role;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.service.ProfileService;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RoleBasedAuthorizationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private ProfileService profileService;

    private static final String PUBLISHERS_URL = "/api/publishers";
    private static final String ADVERTISERS_URL = "/api/advertisers";
    private static final String OFFERS_URL = "/api/offres";
    private static final String LOGIN_URL = "/api/auth/login";
    private static final String PASSWORD = "Password123";

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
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
                    "niche": "%s",
                    "email": "%s",
                    "password": "%s",
                    "bio": "Authorization test",
                    "country": "Morocco"
                }
                """.formatted(Niche.BEAUTY.name(), email, PASSWORD);

        String response = mockMvc.perform(
                        post(PUBLISHERS_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private Long registerAdvertiser(String email) throws Exception {

        String request = """
                {
                    "companyName": "Authorization Company",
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

    private void setStatus(Long profileId, status newStatus) {

        Profile profile = profileRepository.findById(profileId).orElseThrow();
        profile.setStatu(newStatus);
        profileRepository.save(profile);
    }

    private void promoteToAdmin(String email) {

        Profile profile = profileRepository.findByEmail(email).orElseThrow();
        profile.setRole(Role.ADMIN);
        profile.setStatu(status.ACTIVE);
        profileRepository.save(profile);
    }

    private String login(String email) throws Exception {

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
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.accessToken", String.class);
    }

    private String createAdminToken() throws Exception {

        String email = uniqueEmail();
        registerPublisher(email);
        promoteToAdmin(email);
        return login(email);
    }

    private String createAdvertiserToken() throws Exception {

        String email = uniqueEmail();
        Long advertiserId = registerAdvertiser(email);
        setStatus(advertiserId, status.ACTIVE);
        return login(email);
    }

    private String createPublisherToken() throws Exception {

        String email = uniqueEmail();
        Long publisherId = registerPublisher(email);
        setStatus(publisherId, status.ACTIVE);
        return login(email);
    }

    private ResultActions changeProfileStatus(
            Long profileId,
            String accessToken,
            status newStatus) throws Exception {

        String request = """
                {
                    "newStatus": "%s"
                }
                """.formatted(newStatus.name());

        var builder = patch("/api/profiles/{id}/status", profileId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(request);

        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }

        return mockMvc.perform(builder);
    }

    private String offerRequest(Long advertiserId) {

        return """
                {
                    "advertiserId": %d,
                    "title": "Authorization Offer",
                    "description": "Created by an authorized advertiser",
                    "landingUrl": "https://example.com/offer",
                    "niche": "%s",
                    "tags": ["authorization"]
                }
                """.formatted(
                advertiserId,
                com.affiliateLink.offer.entity.enumeration.Niche.TECH.name()
        );
    }

    // ==========================================
    // ADMINISTRATIVE OPERATIONS
    // ==========================================

    @Test
    void adminCanAccessAdministrativeOperation() throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());
        String adminToken = createAdminToken();

        // When & Then
        changeProfileStatus(targetId, adminToken, status.ACTIVE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(targetId))
                .andExpect(jsonPath("$.statu").value("ACTIVE"));
    }

    @Test
    void advertiserCannotAccessAdministrativeOperation() throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());
        String advertiserToken = createAdvertiserToken();

        // When & Then
        changeProfileStatus(targetId, advertiserToken, status.ACTIVE)
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path")
                        .value("/api/profiles/" + targetId + "/status"));

        assertThat(profileRepository.findById(targetId).orElseThrow().getStatu())
                .isEqualTo(status.PENDING);
    }

    @Test
    void publisherCannotAccessAdministrativeOperation() throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());
        String publisherToken = createPublisherToken();

        // When & Then
        changeProfileStatus(targetId, publisherToken, status.ACTIVE)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path")
                        .value("/api/profiles/" + targetId + "/status"));

        assertThat(profileRepository.findById(targetId).orElseThrow().getStatu())
                .isEqualTo(status.PENDING);
    }

    @Test
    void unauthenticatedRequestToAdministrativeOperationReturns401()
            throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());

        // When & Then
        changeProfileStatus(targetId, null, status.ACTIVE)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path")
                        .value("/api/profiles/" + targetId + "/status"));
    }

    // ==========================================
    // ROLE-SPECIFIC ENDPOINTS
    // ==========================================

    @Test
    void authenticatedUsersCanAccessTheirAuthorizedEndpoints() throws Exception {

        // Given
        String publisherToken = createPublisherToken();
        String advertiserToken = createAdvertiserToken();

        // When & Then
        mockMvc.perform(get(PUBLISHERS_URL)
                        .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isOk());

        mockMvc.perform(get(OFFERS_URL)
                        .header("Authorization", "Bearer " + advertiserToken))
                .andExpect(status().isOk());
    }

    @Test
    void advertiserCanCreateOffer() throws Exception {

        // Given
        String email = uniqueEmail();
        Long advertiserId = registerAdvertiser(email);
        setStatus(advertiserId, status.ACTIVE);
        String advertiserToken = login(email);

        // When & Then
        mockMvc.perform(post(OFFERS_URL)
                        .header("Authorization", "Bearer " + advertiserToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(offerRequest(advertiserId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.advertiserId").value(advertiserId))
                .andExpect(jsonPath("$.title").value("Authorization Offer"));
    }

    @Test
    void publisherCannotCreateOffer() throws Exception {

        // Given
        String publisherToken = createPublisherToken();

        // When & Then
        mockMvc.perform(post(OFFERS_URL)
                        .header("Authorization", "Bearer " + publisherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(offerRequest(1L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path").value(OFFERS_URL));
    }

    // ==========================================
    // ACCOUNT SUSPENSION
    // ==========================================

    @Test
    void adminCanSuspendAccount() throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());
        setStatus(targetId, status.ACTIVE);
        String adminToken = createAdminToken();

        // When & Then
        changeProfileStatus(targetId, adminToken, status.SUSPENDED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(targetId))
                .andExpect(jsonPath("$.statu").value("SUSPENDED"));

        assertThat(profileRepository.findById(targetId).orElseThrow().getStatu())
                .isEqualTo(status.SUSPENDED);
    }

    @Test
    void advertiserCannotSuspendAccount() throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());
        setStatus(targetId, status.ACTIVE);
        String advertiserToken = createAdvertiserToken();

        // When & Then
        changeProfileStatus(targetId, advertiserToken, status.SUSPENDED)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"));

        assertThat(profileRepository.findById(targetId).orElseThrow().getStatu())
                .isEqualTo(status.ACTIVE);
    }

    @Test
    void publisherCannotSuspendAccount() throws Exception {

        // Given
        Long targetId = registerPublisher(uniqueEmail());
        setStatus(targetId, status.ACTIVE);
        String publisherToken = createPublisherToken();

        // When & Then
        changeProfileStatus(targetId, publisherToken, status.SUSPENDED)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"));

        assertThat(profileRepository.findById(targetId).orElseThrow().getStatu())
                .isEqualTo(status.ACTIVE);
    }

    // ==========================================
    // METHOD-LEVEL SECURITY
    // ==========================================

    @Test
    void administrativeServiceOperationRequiresAdminAuthority() {

        // Given
        Long targetId = registerPublisherQuietly();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "publisher@example.com",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_PUBLISHER"))
                )
        );

        try {
            // When & Then
            assertThatThrownBy(() ->
                    profileService.changeStatus(targetId, status.ACTIVE))
                    .isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(profileRepository.findById(targetId).orElseThrow().getStatu())
                .isEqualTo(status.PENDING);
    }

    private Long registerPublisherQuietly() {

        String email = uniqueEmail();

        try {
            return registerPublisher(email);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
