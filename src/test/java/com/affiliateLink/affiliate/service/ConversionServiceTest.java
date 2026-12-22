package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.config.AffiliateProperties;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.dto.PostbackResult;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Conversion;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversionServiceTest {

    private static final String EMAIL = "advertiser@example.com";
    private static final Long ADVERTISER_ID = 20L;
    private static final Long LINK_ID = 3L;
    private static final Long PARTICIPATION_ID = 4L;
    private static final Long CAMPAIGN_ID = 1L;
    private static final String ORDER = "ORD-1";

    @Mock ConversionRepository conversionRepository;
    @Mock ClickRepository clickRepository;
    @Mock AffiliateLinkRepository affiliateLinkRepository;
    @Mock ParticipationRepository participationRepository;
    @Mock CommissionRepository commissionRepository;
    @Mock ProfileApi profileApi;
    @Mock OfferApi offerApi;
    @Mock BudgetService budgetService;
    @Mock PlatformTransactionManager transactionManager;
    @Mock AffiliateMetrics affiliateMetrics;

    private ConversionService service;
    private Click click;

    @BeforeEach
    void setUp() {
        AffiliateProperties affiliateProperties = new AffiliateProperties(
                new AffiliateProperties.Attribution(30),
                new AffiliateProperties.Click(600),
                new AffiliateProperties.Postback(5)
        );

        service = new ConversionService(conversionRepository, clickRepository,
                affiliateLinkRepository, participationRepository,
                commissionRepository, profileApi, offerApi, budgetService,
                affiliateProperties, transactionManager, affiliateMetrics);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(EMAIL, null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))));

        lenient().when(profileApi.findAdvertiserIdByEmail(EMAIL)).thenReturn(Optional.of(ADVERTISER_ID));
        lenient().when(conversionRepository.findByAdvertiserIdAndExternalConversionId(ADVERTISER_ID, ORDER))
                .thenReturn(Optional.empty());

        click = new Click(LINK_ID, "hash", true);
        lenient().when(clickRepository.findById(click.getId())).thenReturn(Optional.of(click));
        lenient().when(affiliateLinkRepository.findById(LINK_ID))
                .thenReturn(Optional.of(new AffiliateLink(PARTICIPATION_ID, "code")));
        Participation participation = new Participation(CAMPAIGN_ID, 5L);
        lenient().when(participationRepository.findById(PARTICIPATION_ID))
                .thenReturn(Optional.of(participation));
        lenient().when(conversionRepository.saveAndFlush(any(Conversion.class)))
                .thenAnswer(i -> i.getArgument(0));
        campaign("CPA_FIXED", ADVERTISER_ID);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void campaign(String payoutModel, Long ownerId) {
        lenient().when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(new CampaignInfo(
                CAMPAIGN_ID, 10L, ownerId, "c", LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000"), payoutModel, new BigDecimal("50"), "ACTIVE", "https://shop.test")));
    }

    private PostbackRequest request(ConversionType type) {
        return new PostbackRequest(click.getId(), ORDER, type);
    }

    @Test
    void validPostback_creates201() {
        PostbackResult result = service.declare(request(ConversionType.SALE));

        assertThat(result.created()).isTrue();
        assertThat(result.response().orderId()).isEqualTo(ORDER);
    }

    @Test
    void replayedPostback_returns200_andCreatesNothing() {
        Conversion existing = new Conversion(click.getId(), ADVERTISER_ID, ORDER, ConversionType.SALE);
        when(conversionRepository.findByAdvertiserIdAndExternalConversionId(ADVERTISER_ID, ORDER))
                .thenReturn(Optional.of(existing));

        PostbackResult result = service.declare(request(ConversionType.SALE));

        assertThat(result.created()).isFalse();
        verify(conversionRepository, never()).saveAndFlush(any());
        verify(clickRepository, never()).findById(any());
    }

    @Test
    void unknownClick_404() {
        UUID unknown = UUID.randomUUID();
        when(clickRepository.findById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.declare(new PostbackRequest(unknown, ORDER, ConversionType.SALE)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void campaignOfAnotherAdvertiser_403() {
        campaign("CPA_FIXED", 999L);

        assertThatThrownBy(() -> service.declare(request(ConversionType.SALE)))
                .isInstanceOf(AccessDeniedException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void clickOlderThan30Days_409() {
        ReflectionTestUtils.setField(click, "clickedAt", LocalDateTime.now().minusDays(31));

        assertThatThrownBy(() -> service.declare(request(ConversionType.SALE)))
                .isInstanceOf(ConflictException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void nonBillableClick_409() {
        ReflectionTestUtils.setField(click, "billable", false);

        assertThatThrownBy(() -> service.declare(request(ConversionType.SALE)))
                .isInstanceOf(ConflictException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void signupOnCpaCampaign_409() {
        assertThatThrownBy(() -> service.declare(request(ConversionType.SIGNUP)))
                .isInstanceOf(ConflictException.class);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void saleOnCplCampaign_409() {
        campaign("CPL", ADVERTISER_ID);

        assertThatThrownBy(() -> service.declare(request(ConversionType.SALE)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void cpcCampaign_acceptsBothTypes() {
        campaign("CPC", ADVERTISER_ID);

        assertThat(service.declare(request(ConversionType.SIGNUP)).created()).isTrue();
        assertThat(service.declare(request(ConversionType.SALE)).created()).isTrue();
    }
}