package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.offer.CampaignPaused;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignPausedListenerTest {

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private AffiliateLinkRepository affiliateLinkRepository;

    @Mock
    private AffiliateMetrics affiliateMetrics;

    @InjectMocks
    private CampaignPausedListener listener;

    @Test
    void shouldDeactivateParticipationAndLinkWhenCampaignPaused() {
        // Given
        Participation participation = new Participation(10L, 5L);
        ReflectionTestUtils.setField(participation, "id", 100L);

        AffiliateLink link = new AffiliateLink(100L, "abc123code");
        ReflectionTestUtils.setField(link, "id", 200L);

        when(participationRepository.findByCampaignId(10L))
                .thenReturn(List.of(participation));
        when(affiliateLinkRepository.findByParticipationId(100L))
                .thenReturn(Optional.of(link));

        // When
        listener.onCampaignPaused(new CampaignPaused(10L));

        // Then
        assertThat(participation.getStatus()).isEqualTo("INACTIVE");
        assertThat(link.isActive()).isFalse();
        verify(participationRepository).saveAll(List.of(participation));
        verify(affiliateLinkRepository).findByParticipationId(100L);
        verifyNoMoreInteractions(affiliateLinkRepository);
    }

    @Test
    void shouldDoNothingWhenCampaignHasNoParticipations() {
        // Given
        when(participationRepository.findByCampaignId(99L))
                .thenReturn(List.of());

        // When
        listener.onCampaignPaused(new CampaignPaused(99L));

        // Then
        verify(participationRepository, never()).saveAll(any());
        verify(affiliateLinkRepository, never()).findByParticipationId(anyLong());
    }
}