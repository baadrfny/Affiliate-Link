package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import com.affiliateLink.profile.api.PublisherInfo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {

    private static final String PUBLISHER_EMAIL = "publisher@example.com";
    private static final Long PUBLISHER_ID = 5L;
    private static final Long CAMPAIGN_ID = 1L;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private AffiliateLinkRepository affiliateLinkRepository;

    @Mock
    private ProfileApi profileApi;

    @Mock
    private OfferApi offerApi;

    @InjectMocks
    private ParticipationService participationService;

    @BeforeEach
    void authenticatePublisher() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        PUBLISHER_EMAIL,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_PUBLISHER"))
                )
        );
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private CampaignInfo campaignWithStatus(String status) {
        return new CampaignInfo(
                CAMPAIGN_ID,
                10L,
                20L,
                "Test campaign",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("1000"),
                "CPA_FIXED",
                new BigDecimal("10"),
                status,
                "https://advertiser.example/landing"
        );
    }

    private void publisherWithStatus(String status) {
        when(profileApi.getPublisherByEmail(PUBLISHER_EMAIL))
                .thenReturn(Optional.of(new PublisherInfo(PUBLISHER_ID, status)));
    }

    private void participationCanBeSaved() {
        when(participationRepository.saveAndFlush(any(Participation.class)))
                .thenAnswer(invocation -> {
                    Participation participation = invocation.getArgument(0);
                    ReflectionTestUtils.setField(participation, "id", 77L);
                    return participation;
                });
        when(affiliateLinkRepository.save(any(AffiliateLink.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldJoinActiveCampaignAndCreateAffiliateLink() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignWithStatus("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID))
                .thenReturn(false);
        when(participationRepository.existsByCampaignId(CAMPAIGN_ID))
                .thenReturn(false);
        participationCanBeSaved();

        // When
        ParticipationResponse response = participationService.joinCampaign(CAMPAIGN_ID);

        // Then
        assertThat(response.participationId()).isEqualTo(77L);
        assertThat(response.campaignId()).isEqualTo(CAMPAIGN_ID);
        assertThat(response.trackingCode()).isNotBlank();

        ArgumentCaptor<AffiliateLink> linkCaptor = ArgumentCaptor.forClass(AffiliateLink.class);
        verify(affiliateLinkRepository).save(linkCaptor.capture());
        assertThat(linkCaptor.getValue().getParticipationId()).isEqualTo(77L);
        assertThat(linkCaptor.getValue().getTrackingCode()).isEqualTo(response.trackingCode());
    }

    @Test
    void shouldInitializeBudgetOnlyOnFirstParticipation() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignWithStatus("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID))
                .thenReturn(false);
        when(participationRepository.existsByCampaignId(CAMPAIGN_ID))
                .thenReturn(false);
        participationCanBeSaved();

        // When
        participationService.joinCampaign(CAMPAIGN_ID);

        // Then
        verify(offerApi).initializeAffiliateBudget(CAMPAIGN_ID, new BigDecimal("1000"));
    }

    @Test
    void shouldNotInitializeBudgetWhenCampaignAlreadyHasParticipations() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignWithStatus("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID))
                .thenReturn(false);
        when(participationRepository.existsByCampaignId(CAMPAIGN_ID))
                .thenReturn(true);
        participationCanBeSaved();

        // When
        participationService.joinCampaign(CAMPAIGN_ID);

        // Then
        verify(offerApi, never()).initializeAffiliateBudget(anyLong(), any());
    }

    @Test
    void shouldRejectPendingPublisher() {

        // Given
        publisherWithStatus("PENDING");

        // When & Then
        assertThatThrownBy(() -> participationService.joinCampaign(CAMPAIGN_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Publisher account is not active");

        verifyNoInteractions(offerApi);
        verify(participationRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectNonActiveCampaign() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignWithStatus("PAUSED")));

        // When & Then
        assertThatThrownBy(() -> participationService.joinCampaign(CAMPAIGN_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Campaign is not active");

        verify(participationRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectDuplicateParticipation() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignWithStatus("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID))
                .thenReturn(true);

        // When & Then
        assertThatThrownBy(() -> participationService.joinCampaign(CAMPAIGN_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Publisher already participates in this campaign");

        verify(offerApi, never()).initializeAffiliateBudget(anyLong(), any());
        verify(participationRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectUnknownCampaign() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> participationService.joinCampaign(CAMPAIGN_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldTranslateDatabaseUniquenessViolationToConflict() {

        // Given
        publisherWithStatus("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignWithStatus("ACTIVE")));
        when(participationRepository.existsByCampaignIdAndPublisherId(CAMPAIGN_ID, PUBLISHER_ID))
                .thenReturn(false);
        when(participationRepository.existsByCampaignId(CAMPAIGN_ID))
                .thenReturn(true);
        when(participationRepository.saveAndFlush(any(Participation.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate participation"));

        // When & Then
        assertThatThrownBy(() -> participationService.joinCampaign(CAMPAIGN_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Publisher already participates in this campaign");

        verify(affiliateLinkRepository, never()).save(any());
    }
}
