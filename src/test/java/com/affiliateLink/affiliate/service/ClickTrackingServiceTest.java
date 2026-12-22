package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.config.AffiliateProperties;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClickTrackingServiceTest {

    private static final String CODE = "abc123";
    private static final String IP = "203.0.113.7";
    private static final String HASH = "hashed-ip";
    private static final String LANDING_URL = "https://advertiser.example/landing";
    private static final Long LINK_ID = 10L;
    private static final Long PARTICIPATION_ID = 5L;
    private static final Long CAMPAIGN_ID = 7L;

    @Mock
    private AffiliateLinkRepository affiliateLinkRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private ClickRepository clickRepository;

    @Mock
    private IpHashService ipHashService;

    @Mock
    private OfferApi offerApi;

    @Mock
    private AffiliateMetrics affiliateMetrics;

    @Mock
    private CommissionRepository commissionRepository;

    @Mock
    private BudgetService budgetService;

    @Mock
    private AffiliateProperties affiliateProperties;

    @InjectMocks
    private ClickTrackingService service;

    private AffiliateLink link;
    private Participation participation;
    private CampaignInfo activeCampaign;

    @BeforeEach
    void setUp() {
        link = mock(AffiliateLink.class);
        participation = mock(Participation.class);
        lenient().when(affiliateProperties.click()).thenReturn(new AffiliateProperties.Click(600));
        activeCampaign = new CampaignInfo(
                CAMPAIGN_ID, 1L, 1L, "Campaign",
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(30),
                new BigDecimal("1000"), "CPC", BigDecimal.ONE, "ACTIVE", LANDING_URL);
    }

    private void givenActiveLinkAndParticipationAndCampaign() {
        when(affiliateLinkRepository.findByTrackingCode(CODE)).thenReturn(Optional.of(link));
        when(link.isActive()).thenReturn(true);
        when(link.getId()).thenReturn(LINK_ID);
        when(link.getParticipationId()).thenReturn(PARTICIPATION_ID);
        when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(participation));
        when(participation.getCampaignId()).thenReturn(CAMPAIGN_ID);
        when(participation.getStatus()).thenReturn("ACTIVE");
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(activeCampaign));
    }

    private void givenRecentBillableClick(Optional<Click> recent) {
        when(ipHashService.hash(IP)).thenReturn(HASH);
        when(clickRepository
                .findFirstByAffiliateLinkIdAndIpHashAndBillableTrueAndClickedAtAfterOrderByClickedAtDesc(
                        eq(LINK_ID), eq(HASH), any(LocalDateTime.class)))
                .thenReturn(recent);
    }

    @Test
    void firstClickIsBillable() {
        givenActiveLinkAndParticipationAndCampaign();
        givenRecentBillableClick(Optional.empty());

        ClickTrackingService.ClickResult result = service.trackClick(CODE, IP);

        ArgumentCaptor<Click> captor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).saveAndFlush(captor.capture());
        Click saved = captor.getValue();
        assertThat(saved.isBillable()).isTrue();
        assertThat(saved.getAffiliateLinkId()).isEqualTo(LINK_ID);
        assertThat(saved.getIpHash()).isEqualTo(HASH);
        assertThat(result.clickId()).isEqualTo(saved.getId());
        assertThat(result.destinationUrl()).isEqualTo(LANDING_URL);
    }

    @Test
    void secondClickWithin10MinutesIsNotBillable() {
        givenActiveLinkAndParticipationAndCampaign();
        givenRecentBillableClick(Optional.of(mock(Click.class)));

        ClickTrackingService.ClickResult result = service.trackClick(CODE, IP);

        ArgumentCaptor<Click> captor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().isBillable()).isFalse();
        assertThat(result.clickId()).isNotNull();
        assertThat(result.destinationUrl()).isEqualTo(LANDING_URL);
    }

    @Test
    void clickAfter15MinutesIsBillable() {
        givenActiveLinkAndParticipationAndCampaign();
        givenRecentBillableClick(Optional.empty());

        LocalDateTime before = LocalDateTime.now().minusMinutes(10).minusSeconds(5);
        service.trackClick(CODE, IP);
        LocalDateTime after = LocalDateTime.now().minusMinutes(10).plusSeconds(5);

        ArgumentCaptor<LocalDateTime> sinceCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(clickRepository)
                .findFirstByAffiliateLinkIdAndIpHashAndBillableTrueAndClickedAtAfterOrderByClickedAtDesc(
                        eq(LINK_ID), eq(HASH), sinceCaptor.capture());
        assertThat(sinceCaptor.getValue()).isBetween(before, after);

        ArgumentCaptor<Click> clickCaptor = ArgumentCaptor.forClass(Click.class);
        verify(clickRepository).saveAndFlush(clickCaptor.capture());
        assertThat(clickCaptor.getValue().isBillable()).isTrue();
    }

    @Test
    void unknownCodeThrows404AndDoesNotSaveClick() {
        when(affiliateLinkRepository.findByTrackingCode(CODE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.trackClick(CODE, IP))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(clickRepository, never()).saveAndFlush(any(Click.class));
    }

    @Test
    void inactiveLinkThrows404() {
        when(affiliateLinkRepository.findByTrackingCode(CODE)).thenReturn(Optional.of(link));
        when(link.isActive()).thenReturn(false);

        assertThatThrownBy(() -> service.trackClick(CODE, IP))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(clickRepository, never()).saveAndFlush(any(Click.class));
    }

    @Test
    void inactiveParticipationThrows404() {
        when(affiliateLinkRepository.findByTrackingCode(CODE)).thenReturn(Optional.of(link));
        when(link.isActive()).thenReturn(true);
        when(link.getParticipationId()).thenReturn(PARTICIPATION_ID);
        when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(participation));
        when(participation.getStatus()).thenReturn("PAUSED");

        assertThatThrownBy(() -> service.trackClick(CODE, IP))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(clickRepository, never()).saveAndFlush(any(Click.class));
    }

    @Test
    void inactiveCampaignThrows404() {
        when(affiliateLinkRepository.findByTrackingCode(CODE)).thenReturn(Optional.of(link));
        when(link.isActive()).thenReturn(true);
        when(link.getParticipationId()).thenReturn(PARTICIPATION_ID);
        when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(participation));
        when(participation.getStatus()).thenReturn("ACTIVE");
        when(participation.getCampaignId()).thenReturn(CAMPAIGN_ID);
        CampaignInfo pausedCampaign = new CampaignInfo(
                CAMPAIGN_ID, 1L, 1L, "Paused Campaign",
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(30),
                new BigDecimal("1000"), "CPC", BigDecimal.ONE, "PAUSED", LANDING_URL);
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(pausedCampaign));

        assertThatThrownBy(() -> service.trackClick(CODE, IP))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(clickRepository, never()).saveAndFlush(any(Click.class));
    }
}
