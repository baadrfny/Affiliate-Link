package com.affiliateLink;

import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.offer.BudgetUpdated;
import com.affiliateLink.offer.entity.enumeration.CampaignStatus;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@RecordApplicationEvents
class CommissionValidationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    private static final String PUBLISHERS_URL = "/api/publishers";
    private static final String ADVERTISERS_URL = "/api/advertisers";
    private static final String OFFERS_URL = "/api/offres";
    private static final String LOGIN_URL = "/api/auth/login";
    private static final String POSTBACKS_URL = "/api/postbacks";
    private static final String PASSWORD = "Password123";
    private static final String BUDGET_URL = "/api/campaigns/{campaignId}/budget";
    private static final String COMMISSION_URL = "/api/commissions/{id}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfileRepository profileRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private CommissionRepository commissionRepository;

    @Autowired
    private ApplicationEvents applicationEvents;

    private record Session(Long id, String token) {
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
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

    private Session registerActivePublisher() throws Exception {
        String email = uniqueEmail();
        String request = """
                {
                    "firstName": "Amine",
                    "lastName": "Amrani",
                    "niche": "BEAUTY",
                    "email": "%s",
                    "password": "%s",
                    "bio": "Commission test publisher",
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

        Long id = JsonPath.parse(response).read("$.id", Long.class);
        activate(id);
        return new Session(id, login(email));
    }

    private Session registerActiveAdvertiser() throws Exception {
        String email = uniqueEmail();
        String request = """
                {
                    "companyName": "Commission Company",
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

        Long id = JsonPath.parse(response).read("$.id", Long.class);
        activate(id);
        return new Session(id, login(email));
    }

    private Long createActiveCampaign(Session advertiser) throws Exception {
        String offerRequest = """
                {
                    "advertiserId": %d,
                    "title": "Commission Test Offer",
                    "description": "US5 commission test offer",
                    "landingUrl": "https://example.com/offer",
                    "niche": "TECH",
                    "tags": ["us5"]
                }
                """.formatted(advertiser.id());

        String offerResponse = mockMvc.perform(
                        post(OFFERS_URL)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(offerRequest))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long offerId = JsonPath.parse(offerResponse).read("$.id", Long.class);

        String campaignRequest = """
                {
                    "name": "Commission Campaign",
                    "startDate": "%s",
                    "endDate": "%s",
                    "budget": 1000,
                    "payoutModel": "CPA_FIXED",
                    "payoutValue": 50
                }
                """.formatted(LocalDate.now(), LocalDate.now().plusDays(30));

        String campaignResponse = mockMvc.perform(
                        post("/api/offres/{offerId}/campaigns", offerId)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(campaignRequest))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long campaignId = JsonPath.parse(campaignResponse).read("$.id", Long.class);

        mockMvc.perform(
                        patch("/api/campaigns/{id}/status", campaignId)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNoContent());

        return campaignId;
    }

    private String joinCampaign(Session publisher, Long campaignId) throws Exception {
        String response = mockMvc.perform(
                        post("/api/campaigns/{campaignId}/participations", campaignId)
                                .header("Authorization", "Bearer " + publisher.token()))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return JsonPath.parse(response).read("$.trackingCode", String.class);
    }

    private UUID click(String trackingCode, String ipAddress) throws Exception {
        MvcResult result = mockMvc.perform(
                        get("/r/{code}", trackingCode)
                                .with(request -> {
                                    request.setRemoteAddr(ipAddress);
                                    return request;
                                }))
                .andExpect(status().isFound())
                .andReturn();

        String location = result.getResponse().getHeader("Location");
        String clickId = location.substring(location.indexOf("aff_click_id=") + "aff_click_id=".length());
        return UUID.fromString(clickId);
    }

    private Commission createCommission(
            Session advertiser,
            String trackingCode,
            String orderId,
            String ipAddress
    ) throws Exception {
        UUID clickId = click(trackingCode, ipAddress);

        String postbackRequest = """
                {
                    "clickId": "%s",
                    "orderId": "%s",
                    "type": "SALE"
                }
                """.formatted(clickId, orderId);

        String response = mockMvc.perform(
                        post(POSTBACKS_URL)
                                .header("Authorization", "Bearer " + advertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(postbackRequest))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long conversionId = JsonPath.parse(response).read("$.conversionId", Long.class);
        return commissionRepository.findByConversionId(conversionId).orElseThrow();
    }

    private String decisionRequest(String decision, String reason) {
        return """
                {
                    "decision": "%s",
                    "reason": "%s"
                }
                """.formatted(decision, reason == null ? "" : reason);
    }

    private void assertRemainingBudget(Session advertiser, Long campaignId, String expected) throws Exception {
        mockMvc.perform(
                        get(BUDGET_URL, campaignId)
                                .header("Authorization", "Bearer " + advertiser.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingBudget").value(Double.parseDouble(expected)));
    }

    @Test
    void scenario51_shouldOnlyAllowCampaignAdvertiserToValidateCommission() throws Exception {
        Session owner = registerActiveAdvertiser();
        Session otherAdvertiser = registerActiveAdvertiser();
        Session amine = registerActivePublisher();
        Long campaignId = createActiveCampaign(owner);
        String trackingCode = joinCampaign(amine, campaignId);

        Commission commission = createCommission(owner, trackingCode, "ORD-51", "203.0.113.1");

        assertRemainingBudget(owner, campaignId, "950");

        // Amine, the beneficiary publisher, cannot decide
        mockMvc.perform(
                        patch(COMMISSION_URL, commission.getId())
                                .header("Authorization", "Bearer " + amine.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("VALIDER", null)))
                .andExpect(status().isForbidden());

        // Karim, another advertiser, cannot decide
        mockMvc.perform(
                        patch(COMMISSION_URL, commission.getId())
                                .header("Authorization", "Bearer " + otherAdvertiser.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("VALIDER", null)))
                .andExpect(status().isForbidden());

        assertThat(commissionRepository.findById(commission.getId()).orElseThrow().getStatus())
                .isEqualTo(CommissionStatus.EN_ATTENTE);

        // The campaign advertiser validates the commission
        mockMvc.perform(
                        patch(COMMISSION_URL, commission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("VALIDER", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(commission.getId()))
                .andExpect(jsonPath("$.status").value("VALIDEE"));

        // A validated commission stays deducted from the budget
        assertRemainingBudget(owner, campaignId, "950");

        // A commission cannot change status twice
        mockMvc.perform(
                        patch(COMMISSION_URL, commission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("VALIDER", null)))
                .andExpect(status().isConflict());

        Commission stored = commissionRepository.findById(commission.getId()).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
    }

    @Test
    void scenario52_shouldRefuseCommissionReleaseBudgetAndPublishEventWithoutReactivatingCampaign()
            throws Exception {
        Session owner = registerActiveAdvertiser();
        Session amine = registerActivePublisher();
        Long campaignId = createActiveCampaign(owner);
        String trackingCode = joinCampaign(amine, campaignId);

        Commission firstCommission = createCommission(owner, trackingCode, "ORD-52-A", "203.0.113.2");
        mockMvc.perform(
                        patch(COMMISSION_URL, firstCommission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("VALIDER", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALIDEE"));

        Commission secondCommission = createCommission(owner, trackingCode, "ORD-52-B", "203.0.113.3");
        assertRemainingBudget(owner, campaignId, "900");

        mockMvc.perform(
                        patch("/api/campaigns/{id}/status", campaignId)
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        patch(COMMISSION_URL, secondCommission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("REFUSER", "Vente annulee")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"))
                .andExpect(jsonPath("$.reason").value("Vente annulee"));

        assertRemainingBudget(owner, campaignId, "950");

        List<BudgetUpdated> budgetEvents = applicationEvents.stream(BudgetUpdated.class)
                .filter(event -> campaignId.equals(event.campaignId()))
                .toList();
        assertThat(budgetEvents).isNotEmpty();
        assertThat(budgetEvents.get(budgetEvents.size() - 1).remainingBudget())
                .isEqualByComparingTo("950.00");

        assertThat(campaignRepository.findById(campaignId).orElseThrow().getStatus())
                .isEqualTo(CampaignStatus.PAUSED);

        // A refused commission cannot be decided again and is not released twice
        mockMvc.perform(
                        patch(COMMISSION_URL, secondCommission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("REFUSER", "Vente annulee")))
                .andExpect(status().isConflict());

        mockMvc.perform(
                        patch(COMMISSION_URL, secondCommission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(decisionRequest("VALIDER", null)))
                .andExpect(status().isConflict());

        assertRemainingBudget(owner, campaignId, "950");
        assertThat(commissionRepository.findById(secondCommission.getId()).orElseThrow().getStatus())
                .isEqualTo(CommissionStatus.REFUSEE);
    }

    @Test
    void shouldRejectRefusalWithoutRequiredReason() throws Exception {
        Session owner = registerActiveAdvertiser();
        Session amine = registerActivePublisher();
        Long campaignId = createActiveCampaign(owner);
        String trackingCode = joinCampaign(amine, campaignId);

        Commission commission = createCommission(owner, trackingCode, "ORD-53", "203.0.113.4");

        mockMvc.perform(
                        patch(COMMISSION_URL, commission.getId())
                                .header("Authorization", "Bearer " + owner.token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"REFUSER\",\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());

        Commission stored = commissionRepository.findById(commission.getId()).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        assertRemainingBudget(owner, campaignId, "950");
    }
}
