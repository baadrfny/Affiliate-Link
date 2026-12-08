package com.affiliateLink.offer.service;

import com.affiliateLink.offer.dto.CampaignResponse;
import com.affiliateLink.offer.dto.CreateCampaignRequest;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.Offer;
import com.affiliateLink.offer.entity.enumeration.CampaignStatus;
import com.affiliateLink.offer.entity.enumeration.PayoutModel;
import com.affiliateLink.offer.mapper.CampaignMapper;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OfferRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock
    private CampaignRepository campaignRepository;

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private CampaignMapper campaignMapper;

    @Mock
    private AdvertiserChecker advertiserChecker;

    @Mock
    private AuthenticatedAdvertiserProvider authenticatedAdvertiserProvider;

    @InjectMocks
    private CampaignService campaignService;

    private Offer offerOwnedBy(Long advertiserId) {
        Offer offer = new Offer();
        offer.setId(1L);
        offer.setAdvertiserId(advertiserId);
        return offer;
    }

    private Campaign validCampaignFor(Offer offer) {
        Campaign campaign = new Campaign();
        campaign.setOffer(offer);
        campaign.setStatus(CampaignStatus.DRAFT);
        campaign.setStartDate(LocalDate.now());
        campaign.setEndDate(LocalDate.now().plusDays(10));
        campaign.setBudget(new BigDecimal("1000"));
        campaign.setPayoutModel(PayoutModel.CPA_FIXED);
        campaign.setPayoutValue(new BigDecimal("10"));
        return campaign;
    }

    @Test
    void shouldCreateCampaignOnOwnOffer() {

        // Given
        Offer offer = offerOwnedBy(10L);

        when(authenticatedAdvertiserProvider.currentAdvertiserId()).thenReturn(10L);
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));

        CreateCampaignRequest request = mock(CreateCampaignRequest.class);

        Campaign campaign = validCampaignFor(offer);
        when(campaignMapper.toEntity(request)).thenReturn(campaign);
        when(campaignRepository.save(campaign)).thenReturn(campaign);

        CampaignResponse response = mock(CampaignResponse.class);
        when(campaignMapper.toResponse(campaign)).thenReturn(response);

        // When
        CampaignResponse result = campaignService.createCampaign(1L, request);

        // Then
        assertThat(result).isSameAs(response);
        assertThat(campaign.getOffer()).isSameAs(offer);
        assertThat(offer.getCampaigns()).contains(campaign);
        verify(authenticatedAdvertiserProvider).checkOwnership(10L);
        verify(advertiserChecker).checkCanPublish(10L);
        verify(campaignRepository).save(campaign);
    }

    @Test
    void shouldRejectCampaignCreationOnAnotherAdvertisersOffer() {

        // Given
        Offer offer = offerOwnedBy(20L);

        when(authenticatedAdvertiserProvider.currentAdvertiserId()).thenReturn(10L);
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));

        doThrow(new AccessDeniedException("You are not allowed to modify this resource"))
                .when(authenticatedAdvertiserProvider)
                .checkOwnership(20L);

        CreateCampaignRequest request = mock(CreateCampaignRequest.class);

        // When & Then
        assertThatThrownBy(() -> campaignService.createCampaign(1L, request))
                .isInstanceOf(AccessDeniedException.class);

        verify(campaignMapper, never()).toEntity(any());
        verify(advertiserChecker, never()).checkCanPublish(any());
        verify(campaignRepository, never()).save(any());
    }

    @Test
    void shouldChangeStatusOfOwnCampaign() {

        // Given
        Offer offer = offerOwnedBy(10L);
        Campaign campaign = validCampaignFor(offer);

        when(campaignRepository.findById(5L)).thenReturn(Optional.of(campaign));
        when(campaignRepository.findByOfferIdAndStatus(1L, CampaignStatus.ACTIVE))
                .thenReturn(List.of());

        // When
        campaignService.changeStatus(5L, CampaignStatus.ACTIVE);

        // Then
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ACTIVE);
        verify(authenticatedAdvertiserProvider).checkOwnership(10L);
    }

    @Test
    void shouldRejectStatusChangeOfAnotherAdvertisersCampaign() {

        // Given
        Offer offer = offerOwnedBy(20L);
        Campaign campaign = validCampaignFor(offer);

        when(campaignRepository.findById(5L)).thenReturn(Optional.of(campaign));

        doThrow(new AccessDeniedException("You are not allowed to modify this resource"))
                .when(authenticatedAdvertiserProvider)
                .checkOwnership(20L);

        // When & Then
        assertThatThrownBy(() -> campaignService.changeStatus(5L, CampaignStatus.ACTIVE))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
        verify(campaignRepository, never())
                .findByOfferIdAndStatus(any(), any());
    }
}
