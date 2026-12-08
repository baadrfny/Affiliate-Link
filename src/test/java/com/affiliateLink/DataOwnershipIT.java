package com.affiliateLink;

import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.Offer;
import com.affiliateLink.offer.entity.enumeration.CampaignStatus;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OfferRepository;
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

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class DataOwnershipIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    private static final String ADVERTISERS_URL = "/api/advertisers";
    private static final String OFFERS_URL = "/api/offres";
    private static final String LOGIN_URL = "/api/auth/login";
    private static final String PASSWORD = "Password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private OfferRepository offerRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    private record AdvertiserSession(Long id, String token) {
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    private String advertiserRequest(String email) {
        return """
                {
                    "companyName": "Ownership Company",
                    "sector": "Technology",
                    "email": "%s",
                    "password": "%s",
                    "website": "https://example.com"
                }
                """.formatted(email, PASSWORD);
    }

    private String offerRequest(Long advertiserId, String title) {
        return """
                {
                    "advertiserId": %d,
                    "title": "%s",
                    "description": "Ownership test offer",
                    "landingUrl": "https://example.com/offer",
                    "niche": "TECH",
                    "tags": ["ownership"]
                }
                """.formatted(advertiserId, title);
    }

    private String updateOfferRequest(String title) {
        return """
                {
                    "title": "%s",
                    "description": "Updated by the owner",
                    "landingUrl": "https://example.com/updated",
                    "niche": "GAMING",
                    "tags": ["updated"]
                }
                """.formatted(title);
    }

    private String campaignRequest(String name) {
        return """
                {
                    "name": "%s",
                    "startDate": "%s",
                    "endDate": "%s",
                    "budget": 1000,
                    "payoutModel": "CPA_FIXED",
                    "payoutValue": 10
                }
                """.formatted(name, LocalDate.now(), LocalDate.now().plusDays(30));
    }

    private String campaignStatusRequest(String newStatus) {
        return """
                {
                    "status": "%s"
                }
                """.formatted(newStatus);
    }

    private AdvertiserSession registerActiveAdvertiser() throws Exception {

        String email = uniqueEmail();

        String response = mockMvc.perform(
                        post(ADVERTISERS_URL)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(advertiserRequest(email)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long advertiserId = JsonPath.parse(response).read("$.id", Long.class);

        Profile profile = profileRepository.findById(advertiserId).orElseThrow();
        profile.setStatu(status.ACTIVE);
        profileRepository.save(profile);

        return new AdvertiserSession(advertiserId, login(email));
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

    private Long createOffer(String token, Long advertiserId, String title)
            throws Exception {

        String response = mockMvc.perform(
                        post(OFFERS_URL)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(offerRequest(advertiserId, title)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private Long createCampaign(String token, Long offerId) throws Exception {

        String response = mockMvc.perform(
                        post("/api/offres/{offerId}/campaigns", offerId)
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignRequest("Ownership Campaign")))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    // ==========================================
    // OFFERS
    // ==========================================

    @Test
    void shouldCreateOfferWithAuthenticatedAdvertiserIgnoringClientSuppliedId()
            throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        AdvertiserSession other = registerActiveAdvertiser();

        // When: the body claims the offer belongs to the other advertiser
        String response = mockMvc.perform(
                        post(OFFERS_URL)
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(offerRequest(other.id(), "Ownership Offer")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.advertiserId").value(owner.id()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long offerId = JsonPath.parse(response).read("$.id", Long.class);

        // Then: the authenticated identity wins over the client-supplied id
        assertThat(offerRepository.findById(offerId).orElseThrow().getAdvertiserId())
                .isEqualTo(owner.id());
    }

    @Test
    void shouldUpdateOwnOffer() throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        Long offerId = createOffer(owner.token(), owner.id(), "Original Title");

        // When & Then
        mockMvc.perform(
                        put("/api/offres/{id}", offerId)
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateOfferRequest("Updated Title")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(offerId))
                .andExpect(jsonPath("$.title").value("Updated Title"));

        assertThat(offerRepository.findById(offerId).orElseThrow().getTitle())
                .isEqualTo("Updated Title");
    }

    @Test
    void shouldRejectUpdatingAnotherAdvertisersOffer() throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        AdvertiserSession attacker = registerActiveAdvertiser();
        Long offerId = createOffer(owner.token(), owner.id(), "Original Title");

        // When & Then
        mockMvc.perform(
                        put("/api/offres/{id}", offerId)
                                .header("Authorization", "Bearer " + attacker.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(updateOfferRequest("Hijacked Title")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path").value("/api/offres/" + offerId));

        Offer stored = offerRepository.findById(offerId).orElseThrow();
        assertThat(stored.getTitle()).isEqualTo("Original Title");
        assertThat(stored.getAdvertiserId()).isEqualTo(owner.id());
    }

    // ==========================================
    // CAMPAIGNS
    // ==========================================

    @Test
    void shouldCreateCampaignOnOwnOffer() throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        Long offerId = createOffer(owner.token(), owner.id(), "Campaign Offer");

        // When & Then
        Long campaignId = createCampaign(owner.token(), offerId);

        Campaign stored = campaignRepository.findById(campaignId).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(CampaignStatus.DRAFT);
    }

    @Test
    void shouldRejectCreatingCampaignOnAnotherAdvertisersOffer() throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        AdvertiserSession attacker = registerActiveAdvertiser();
        Long offerId = createOffer(owner.token(), owner.id(), "Campaign Offer");

        long campaignsBefore = campaignRepository.count();

        // When & Then
        mockMvc.perform(
                        post("/api/offres/{offerId}/campaigns", offerId)
                                .header("Authorization", "Bearer " + attacker.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignRequest("Forbidden Campaign")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path")
                        .value("/api/offres/" + offerId + "/campaigns"));

        assertThat(campaignRepository.count()).isEqualTo(campaignsBefore);
    }

    @Test
    void shouldChangeStatusOfOwnCampaign() throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        Long offerId = createOffer(owner.token(), owner.id(), "Campaign Offer");
        Long campaignId = createCampaign(owner.token(), offerId);

        // When & Then
        mockMvc.perform(
                        patch("/api/campaigns/{id}/status", campaignId)
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignStatusRequest("ACTIVE")))
                .andExpect(status().isNoContent());

        assertThat(campaignRepository.findById(campaignId).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.ACTIVE);
    }

    @Test
    void shouldRejectChangingAnotherAdvertisersCampaignStatus() throws Exception {

        // Given
        AdvertiserSession owner = registerActiveAdvertiser();
        AdvertiserSession attacker = registerActiveAdvertiser();
        Long offerId = createOffer(owner.token(), owner.id(), "Campaign Offer");
        Long campaignId = createCampaign(owner.token(), offerId);

        // When & Then
        mockMvc.perform(
                        patch("/api/campaigns/{id}/status", campaignId)
                                .header("Authorization", "Bearer " + attacker.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignStatusRequest("ACTIVE")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.path")
                        .value("/api/campaigns/" + campaignId + "/status"));

        assertThat(campaignRepository.findById(campaignId).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.DRAFT);
    }
}
