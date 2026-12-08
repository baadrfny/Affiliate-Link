package com.affiliateLink.offer.service;

import com.affiliateLink.offer.dto.CreateOfferRequest;
import com.affiliateLink.offer.dto.OfferDetailResponse;
import com.affiliateLink.offer.dto.UpdateOfferRequest;
import com.affiliateLink.offer.entity.Offer;
import com.affiliateLink.offer.mapper.OfferMapper;
import com.affiliateLink.offer.repository.OfferRepository;
import com.affiliateLink.offer.repository.TagRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private TagRepository tagRepository;

    @Mock
    private OfferMapper offerMapper;

    @Mock
    private AdvertiserChecker advertiserChecker;

    @Mock
    private AuthenticatedAdvertiserProvider authenticatedAdvertiserProvider;

    @InjectMocks
    private OfferService offerService;

    @Test
    void shouldRejectOfferWhenAdvertiserCannotPublish() {

        // Given
        CreateOfferRequest request = mock(CreateOfferRequest.class);

        when(authenticatedAdvertiserProvider.currentAdvertiserId()).thenReturn(1L);

        doThrow(new IllegalStateException("Advertiser cannot publish"))
                .when(advertiserChecker)
                .checkCanPublish(1L);

        // When & Then
        assertThatThrownBy(() -> offerService.createOffer(request))
                .isInstanceOf(IllegalStateException.class);

        verify(offerRepository, never()).save(any());
    }

    @Test
    void shouldAssociateOfferWithAuthenticatedAdvertiserIgnoringRequestId() {

        // Given
        CreateOfferRequest request = mock(CreateOfferRequest.class);

        when(authenticatedAdvertiserProvider.currentAdvertiserId()).thenReturn(10L);

        Offer mapped = new Offer();
        when(offerMapper.toEntity(request)).thenReturn(mapped);
        when(offerRepository.save(mapped)).thenReturn(mapped);

        OfferDetailResponse detail = mock(OfferDetailResponse.class);
        when(offerMapper.toDetailResponse(mapped)).thenReturn(detail);

        // When
        OfferDetailResponse result = offerService.createOffer(request);

        // Then
        assertThat(result).isSameAs(detail);
        assertThat(mapped.getAdvertiserId()).isEqualTo(10L);
        verify(advertiserChecker).checkCanPublish(10L);
        verify(request, never()).advertiserId();
    }

    @Test
    void shouldAllowUpdatingOwnOffer() {

        // Given
        Long offerId = 5L;

        Offer offer = new Offer();
        offer.setAdvertiserId(10L);

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));
        when(offerRepository.save(offer)).thenReturn(offer);

        OfferDetailResponse detail = mock(OfferDetailResponse.class);
        when(offerMapper.toDetailResponse(offer)).thenReturn(detail);

        UpdateOfferRequest request = mock(UpdateOfferRequest.class);

        // When
        OfferDetailResponse result = offerService.updateOffer(offerId, request);

        // Then
        assertThat(result).isSameAs(detail);
        verify(authenticatedAdvertiserProvider).checkOwnership(10L);
        verify(offerMapper).updateEntity(request, offer);
        verify(offerRepository).save(offer);
    }

    @Test
    void shouldRejectUpdatingAnotherAdvertisersOffer() {

        // Given
        Long offerId = 5L;

        Offer offer = new Offer();
        offer.setAdvertiserId(20L);

        when(offerRepository.findById(offerId)).thenReturn(Optional.of(offer));

        doThrow(new AccessDeniedException("You are not allowed to modify this resource"))
                .when(authenticatedAdvertiserProvider)
                .checkOwnership(20L);

        UpdateOfferRequest request = mock(UpdateOfferRequest.class);

        // When & Then
        assertThatThrownBy(() -> offerService.updateOffer(offerId, request))
                .isInstanceOf(AccessDeniedException.class);

        verify(offerMapper, never()).updateEntity(any(), any());
        verify(offerRepository, never()).save(any());
    }
}
