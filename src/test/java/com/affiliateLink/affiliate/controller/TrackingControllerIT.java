package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.Offer;
import com.affiliateLink.offer.entity.enumeration.CampaignStatus;
import com.affiliateLink.offer.entity.enumeration.Niche;
import com.affiliateLink.offer.entity.enumeration.PayoutModel;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OfferRepository;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.entity.enums.Role;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.internal.repository.PublisherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TrackingControllerIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    private static final String LANDING_URL = "https://advertiser.example/landing";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PublisherRepository publisherRepository;

    @Autowired
    private OfferRepository offerRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private AffiliateLinkRepository affiliateLinkRepository;

    private String trackingCode;

    @BeforeEach
    void setUp() {

        Publisher publisher = new Publisher();
        publisher.setEmail("tracking-" + UUID.randomUUID() + "@example.com");
        publisher.setPassword("Password123");
        publisher.setRole(Role.PUBLISHER);
        publisher.setStatu(status.ACTIVE);
        publisher.setFirstName("Tracking");
        publisher.setLastName("Publisher");
        publisher.setNiche(com.affiliateLink.profile.internal.entity.enumStatus.Niche.TECH);
        Publisher savedPublisher = publisherRepository.save(publisher);

        Offer offer = new Offer();
        offer.setAdvertiserId(1L);
        offer.setTitle("Tracking Offer");
        offer.setDescription("Tracking IT offer");
        offer.setLandingUrl(LANDING_URL);
        offer.setNiche(Niche.TECH);
        Offer savedOffer = offerRepository.save(offer);

        Campaign campaign = new Campaign();
        campaign.setName("Tracking Campaign");
        campaign.setStartDate(LocalDate.now().minusDays(1));
        campaign.setEndDate(LocalDate.now().plusDays(30));
        campaign.setBudget(new BigDecimal("1000"));
        campaign.setPayoutModel(PayoutModel.CPC);
        campaign.setPayoutValue(BigDecimal.ONE);
        campaign.setStatus(CampaignStatus.ACTIVE);
        campaign.setOffer(savedOffer);
        Campaign savedCampaign = campaignRepository.save(campaign);

        Participation participation =
                new Participation(savedCampaign.getId(), savedPublisher.getId());
        Participation savedParticipation = participationRepository.save(participation);

        trackingCode = UUID.randomUUID().toString().replace("-", "");
        affiliateLinkRepository.save(
                new AffiliateLink(savedParticipation.getId(), trackingCode));
    }

    @Test
    void validCodeReturns302WithAffClickId() throws Exception {
        mockMvc.perform(get("/r/{code}", trackingCode))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", allOf(
                        startsWith(LANDING_URL),
                        containsString("aff_click_id="))));
    }

    @Test
    void unknownCodeReturns404() throws Exception {
        mockMvc.perform(get("/r/{code}", "unknown-code"))
                .andExpect(status().isNotFound());
    }

    @Test
    void redirectIsPublicButOtherRoutesRequireToken() throws Exception {
        mockMvc.perform(get("/r/{code}", trackingCode))
                .andExpect(status().isFound());

        mockMvc.perform(post("/api/campaigns/{campaignId}/participations", 1L))
                .andExpect(status().isUnauthorized());
    }
}
