package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.AdvertiserDashboardItem;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.repository.AdvertiserDashboardRepository;
import com.affiliateLink.common.PageResponse;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdvertiserDashboardServiceTest {

    private static final String EMAIL = "salma@example.com";
    private static final Long SALMA_ID = 20L;
    private static final Long KARIM_ID = 99L;
    private static final Long CAMPAIGN_ID = 1L;

    @Mock
    private AdvertiserDashboardRepository repository;

    @Mock
    private OfferApi offerApi;

    @Mock
    private ProfileApi profileApi;

    @InjectMocks
    private AdvertiserDashboardService service;

    @BeforeEach
    void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        EMAIL, null, List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))));
        lenient().when(profileApi.findAdvertiserIdByEmail(EMAIL)).thenReturn(Optional.of(SALMA_ID));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private CampaignInfo campaignOwnedBy(Long advertiserId) {
        return new CampaignInfo(CAMPAIGN_ID, 10L, advertiserId, "Serum eclat",
                LocalDate.now(), LocalDate.now().plusDays(30),
                new BigDecimal("1000.00"), "CPA_FIXED", new BigDecimal("50.00"),
                "ACTIVE", "https://example.com/serum");
    }

    private Commission refusedCommission(Long id, String reason) {
        Commission commission = new Commission(10L, CAMPAIGN_ID, 5L, new BigDecimal("50.00"));
        ReflectionTestUtils.setField(commission, "id", id);
        commission.refuse(reason);
        return commission;
    }

    // ---------- ownership ----------

    @Test
    void dashboardOfAnotherAdvertiserIsForbidden() {
        assertThatThrownBy(() -> service.getDashboard(KARIM_ID, 0, 10))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(offerApi, repository);
    }

    @Test
    void campaignOfAnotherAdvertiserIsForbidden() {
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaignOwnedBy(KARIM_ID)));

        assertThatThrownBy(() -> service.getCampaignDashboard(CAMPAIGN_ID))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void unknownCampaignIsNotFound() {
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getCampaignDashboard(CAMPAIGN_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- scenario 6.1 ----------

    @Test
    void scenario61_indicatorsAndBudgetAreComputedFromAggregations() {
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaignOwnedBy(SALMA_ID)));

        // 3 clicks: 2 billable, 1 non billable
        when(repository.countClicks(any())).thenReturn(List.of(
                new Object[]{CAMPAIGN_ID, true, 2L},
                new Object[]{CAMPAIGN_ID, false, 1L}));
        // 2 conversions
        when(repository.countConversions(any())).thenReturn(
                List.<Object[]>of(new Object[]{CAMPAIGN_ID, 2L}));
        // 50 validated, 50 refused
        when(repository.sumCommissionsByStatus(any())).thenReturn(List.of(
                new Object[]{CAMPAIGN_ID, CommissionStatus.VALIDEE, new BigDecimal("50.00")},
                new Object[]{CAMPAIGN_ID, CommissionStatus.REFUSEE, new BigDecimal("50.00")}));
        when(repository.findByStatus(any(), any())).thenReturn(
                List.of(refusedCommission(8L, "Order cancelled")));

        AdvertiserDashboardItem item = service.getCampaignDashboard(CAMPAIGN_ID);

        assertThat(item.billableClicks()).isEqualTo(2);
        assertThat(item.nonBillableClicks()).isEqualTo(1);
        assertThat(item.conversions()).isEqualTo(2);

        assertThat(item.validatedEarnings()).isEqualByComparingTo("50.00");
        assertThat(item.pendingEarnings()).isEqualByComparingTo("0.00");
        // refused commission is NOT counted in the earnings
        assertThat(item.totalEarnings()).isEqualByComparingTo("50.00");

        // 50 MAD committed out of 1000 MAD
        assertThat(item.totalBudget()).isEqualByComparingTo("1000.00");
        assertThat(item.committedBudget()).isEqualByComparingTo("50.00");
        assertThat(item.remainingBudget()).isEqualByComparingTo("950.00");

        // refused commission is shown with its reason
        assertThat(item.refusedCommissions()).hasSize(1);
        assertThat(item.refusedCommissions().get(0).reason()).isEqualTo("Order cancelled");
    }

    @Test
    void campaignWithoutActivityReturnsZeros() {
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaignOwnedBy(SALMA_ID)));
        when(repository.countClicks(any())).thenReturn(List.of());
        when(repository.countConversions(any())).thenReturn(List.of());
        when(repository.sumCommissionsByStatus(any())).thenReturn(List.of());
        when(repository.findByStatus(any(), any())).thenReturn(List.of());

        AdvertiserDashboardItem item = service.getCampaignDashboard(CAMPAIGN_ID);

        assertThat(item.billableClicks()).isZero();
        assertThat(item.conversions()).isZero();
        assertThat(item.committedBudget()).isEqualByComparingTo("0.00");
        assertThat(item.remainingBudget()).isEqualByComparingTo("1000.00");
        assertThat(item.refusedCommissions()).isEmpty();
    }

    // ---------- pagination ----------

    @Test
    void dashboardIsPaginated() {
        PageImpl<CampaignInfo> page = new PageImpl<>(
                List.of(campaignOwnedBy(SALMA_ID)), PageRequest.of(1, 1), 3);
        when(offerApi.findCampaignsByAdvertiser(any(), any())).thenReturn(page);
        when(repository.countClicks(any())).thenReturn(List.of());
        when(repository.countConversions(any())).thenReturn(List.of());
        when(repository.sumCommissionsByStatus(any())).thenReturn(List.of());
        when(repository.findByStatus(any(), any())).thenReturn(List.of());

        PageResponse<AdvertiserDashboardItem> response = service.getDashboard(SALMA_ID, 1, 1);

        assertThat(response.content()).hasSize(1);
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(1);
        assertThat(response.totalElements()).isEqualTo(3);
        assertThat(response.totalPages()).isEqualTo(3);
    }

    @Test
    void emptyPageDoesNotRunAggregations() {
        when(offerApi.findCampaignsByAdvertiser(any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        PageResponse<AdvertiserDashboardItem> response = service.getDashboard(SALMA_ID, 0, 10);

        assertThat(response.content()).isEmpty();
        verifyNoInteractions(repository);
    }
}