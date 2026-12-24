package com.affiliateLink;

import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.repository.CampaignRepository;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ParticipationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    private static final String PUBLISHERS_URL = "/api/publishers";
    private static final String ADVERTISERS_URL = "/api/advertisers";
    private static final String OFFERS_URL = "/api/offres";
    private static final String LOGIN_URL = "/api/auth/login";
    private static final String PASSWORD = "Password123";
    private static final String CAMPAIGN_BUDGET = "1000";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private AffiliateLinkRepository affiliateLinkRepository;

    private record AdvertiserSession(Long id, String token) {
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private Long registerPublisher(String email) throws Exception {

        String request = """
                {
                    "firstName": "Ahmed",
                    "lastName": "Amrani",
                    "niche": "BEAUTY",
                    "email": "%s",
                    "password": "%s",
                    "bio": "Participation test",
                    "country": "Morocco"
                }
                """.formatted(email, PASSWORD);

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

    private void activate(Long profileId) {

        Profile profile = profileRepository.findById(profileId).orElseThrow();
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

    private String loginAsActivePublisher() throws Exception {

        String email = uniqueEmail();
        activate(registerPublisher(email));
        return login(email);
    }

    private AdvertiserSession registerActiveAdvertiser() throws Exception {

        String email = uniqueEmail();

        String request = """
                {
                    "companyName": "Participation Company",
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

        Long advertiserId = JsonPath.parse(response).read("$.id", Long.class);
        activate(advertiserId);

        return new AdvertiserSession(advertiserId, login(email));
    }

    private String offerRequest(Long advertiserId, String title) {
        return """
                {
                    "advertiserId": %d,
                    "title": "%s",
                    "description": "Participation test offer",
                    "landingUrl": "https://example.com/offer",
                    "niche": "TECH",
                    "tags": ["participation"]
                }
                """.formatted(advertiserId, title);
    }

    private String campaignRequest(String name) {
        return """
                {
                    "name": "%s",
                    "startDate": "%s",
                    "endDate": "%s",
                    "budget": %s,
                    "payoutModel": "CPA_FIXED",
                    "payoutValue": 10
                }
                """.formatted(name, LocalDate.now(), LocalDate.now().plusDays(30), CAMPAIGN_BUDGET);
    }

    private String campaignStatusRequest(String newStatus) {
        return """
                {
                    "status": "%s"
                }
                """.formatted(newStatus);
    }

    private Long createOffer(AdvertiserSession advertiser, String title) throws Exception {

        String response = mockMvc.perform(
                        post(OFFERS_URL)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(offerRequest(advertiser.id(), title)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private Long createCampaign(AdvertiserSession advertiser, Long offerId, String name)
            throws Exception {

        String response = mockMvc.perform(
                        post("/api/offres/{offerId}/campaigns", offerId)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignRequest(name)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.id", Long.class);
    }

    private void changeCampaignStatus(AdvertiserSession advertiser, Long campaignId,
                                      String newStatus) throws Exception {

        mockMvc.perform(
                        patch("/api/campaigns/{id}/status", campaignId)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignStatusRequest(newStatus)))
                .andExpect(status().isNoContent());
    }

    private Long createActiveCampaign(AdvertiserSession advertiser, String name) throws Exception {

        Long offerId = createOffer(advertiser, name + " Offer");
        Long campaignId = createCampaign(advertiser, offerId, name);
        changeCampaignStatus(advertiser, campaignId, "ACTIVE");
        return campaignId;
    }

    // ==========================================
    // TESTS
    // ==========================================

    @Test
    void shouldCreateParticipationAndAffiliateLinkForActivePublisher() throws Exception {

        // Given
        AdvertiserSession advertiser = registerActiveAdvertiser();
        Long campaignId = createActiveCampaign(advertiser, "Joinable Campaign");
        String publisherToken = loginAsActivePublisher();

        long linksBefore = affiliateLinkRepository.count();

        // When
        String response = mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.campaignId").value(campaignId))
                .andExpect(jsonPath("$.participationId").isNumber())
                .andExpect(jsonPath("$.trackingCode").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Then: one participation and one affiliate link
        Long participationId = JsonPath.parse(response).read("$.participationId", Long.class);
        Participation participation = participationRepository.findById(participationId).orElseThrow();
        assertThat(participation.getCampaignId()).isEqualTo(campaignId);
        assertThat(affiliateLinkRepository.count()).isEqualTo(linksBefore + 1);

        // Then: the campaign budget was initialized from the total budget
        Campaign campaign = campaignRepository.findById(campaignId).orElseThrow();
        assertThat(campaign.getReservedBudget()).isEqualByComparingTo(CAMPAIGN_BUDGET);
    }

    @Test
    void shouldInitializeBudgetOnceAndGiveEachParticipationAUniqueLink() throws Exception {

        // Given
        AdvertiserSession advertiser = registerActiveAdvertiser();
        Long campaignId = createActiveCampaign(advertiser, "Shared Campaign");
        String firstPublisher = loginAsActivePublisher();
        String secondPublisher = loginAsActivePublisher();

        // When
        String firstResponse = mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + firstPublisher))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String secondResponse = mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + secondPublisher))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Then: links are different
        String firstCode = JsonPath.parse(firstResponse).read("$.trackingCode", String.class);
        String secondCode = JsonPath.parse(secondResponse).read("$.trackingCode", String.class);
        assertThat(firstCode).isNotEqualTo(secondCode);

        List<String> codes = affiliateLinkRepository.findAll().stream()
                .map(link -> link.getTrackingCode())
                .toList();
        assertThat(codes).doesNotHaveDuplicates();

        // Then: the budget is still the total budget, not doubled
        Campaign campaign = campaignRepository.findById(campaignId).orElseThrow();
        assertThat(campaign.getReservedBudget()).isEqualByComparingTo(CAMPAIGN_BUDGET);
    }

    @Test
    void shouldRejectDuplicateParticipation() throws Exception {

        // Given
        AdvertiserSession advertiser = registerActiveAdvertiser();
        Long campaignId = createActiveCampaign(advertiser, "Duplicate Campaign");
        String publisherToken = loginAsActivePublisher();

        mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isCreated());

        long participationsBefore = participationRepository.count();

        // When & Then
        mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertThat(participationRepository.count()).isEqualTo(participationsBefore);
    }

    @Test
    void shouldRejectAdvertiser() throws Exception {

        // Given
        AdvertiserSession advertiser = registerActiveAdvertiser();
        Long campaignId = createActiveCampaign(advertiser, "Advertiser Campaign");

        // When & Then
        mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + advertiser.token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void shouldRejectPausedCampaign() throws Exception {

        // Given
        AdvertiserSession advertiser = registerActiveAdvertiser();
        Long campaignId = createActiveCampaign(advertiser, "Paused Campaign");
        changeCampaignStatus(advertiser, campaignId, "PAUSED");
        String publisherToken = loginAsActivePublisher();

        // When & Then
        mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        Campaign campaign = campaignRepository.findById(campaignId).orElseThrow();
        assertThat(campaign.getReservedBudget()).isEqualByComparingTo("0");
    }
}
