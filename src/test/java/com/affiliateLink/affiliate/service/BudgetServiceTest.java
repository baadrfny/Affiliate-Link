package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.BudgetResponse;
import com.affiliateLink.affiliate.entity.Budget;
import com.affiliateLink.affiliate.repository.BudgetRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.offer.BudgetUpdated;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    private static final Long CAMPAIGN_ID = 1L;
    private static final Long OWNER_ID = 20L;

    @Mock BudgetRepository budgetRepository;
    @Mock OfferApi offerApi;
    @Mock ProfileApi profileApi;
    @Mock ApplicationEventPublisher events;
    @InjectMocks BudgetService service;

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    private static Budget budget(String total, String remaining) {
        Budget b = newBudget();
        ReflectionTestUtils.setField(b, "campaignId", CAMPAIGN_ID);
        ReflectionTestUtils.setField(b, "totalBudget", new BigDecimal(total));
        ReflectionTestUtils.setField(b, "remainingBudget", new BigDecimal(remaining));
        return b;
    }

    private static Budget newBudget() {
        try {
            var c = Budget.class.getDeclaredConstructor();
            c.setAccessible(true);
            return c.newInstance();
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private CampaignInfo campaign() {
        return new CampaignInfo(CAMPAIGN_ID, 10L, OWNER_ID, "c", LocalDate.now(),
                LocalDate.now().plusDays(30), new BigDecimal("1000"), "CPA_FIXED",
                new BigDecimal("50"), "ACTIVE", "https://shop.test");
    }

    private void authenticate(String email) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(email, null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))));
    }

    @Test
    void reserve_deductsAmount_andPublishesEventWithAbsoluteRemaining() {
        when(budgetRepository.findByCampaignIdForUpdate(CAMPAIGN_ID))
                .thenReturn(Optional.of(budget("1000.00", "1000.00")));

        BigDecimal remaining = service.reserve(CAMPAIGN_ID, new BigDecimal("50.00"));

        assertThat(remaining).isEqualByComparingTo("950.00");
        ArgumentCaptor<BudgetUpdated> captor = ArgumentCaptor.forClass(BudgetUpdated.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().campaignId()).isEqualTo(CAMPAIGN_ID);
        assertThat(captor.getValue().remainingBudget()).isEqualByComparingTo("950.00");
    }

    @Test
    void reserve_insufficient_409_noEvent() {
        when(budgetRepository.findByCampaignIdForUpdate(CAMPAIGN_ID))
                .thenReturn(Optional.of(budget("1000.00", "30.00")));

        assertThatThrownBy(() -> service.reserve(CAMPAIGN_ID, new BigDecimal("50.00")))
                .isInstanceOf(ConflictException.class);
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void reserve_exactRemaining_reachesZero() {
        when(budgetRepository.findByCampaignIdForUpdate(CAMPAIGN_ID))
                .thenReturn(Optional.of(budget("1000.00", "50.00")));

        assertThat(service.reserve(CAMPAIGN_ID, new BigDecimal("50.00"))).isEqualByComparingTo("0");
    }

    @Test
    void reserve_firstTime_createsBudgetFromOfferTotal() {
        when(budgetRepository.findByCampaignIdForUpdate(CAMPAIGN_ID))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(budget("1000.00", "1000.00")));
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign()));

        service.reserve(CAMPAIGN_ID, new BigDecimal("50.00"));

        verify(budgetRepository).insertIfAbsent(CAMPAIGN_ID, new BigDecimal("1000"));
    }

    @Test
    void release_addsAmountBackToRemaining_andPublishesEventWithNewRemaining() {
        when(budgetRepository.findByCampaignIdForUpdate(CAMPAIGN_ID))
                .thenReturn(Optional.of(budget("1000.00", "900.00")));

        BigDecimal remaining = service.release(CAMPAIGN_ID, new BigDecimal("50.00"));

        assertThat(remaining).isEqualByComparingTo("950.00");
        ArgumentCaptor<BudgetUpdated> captor = ArgumentCaptor.forClass(BudgetUpdated.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().campaignId()).isEqualTo(CAMPAIGN_ID);
        assertThat(captor.getValue().remainingBudget()).isEqualByComparingTo("950.00");
        verifyNoInteractions(offerApi);
    }

    @Test
    void getBudget_owner_seesRemainingAndCommissions() {
        authenticate("owner@example.com");
        when(profileApi.findAdvertiserIdByEmail("owner@example.com")).thenReturn(Optional.of(OWNER_ID));
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign()));
        when(budgetRepository.findById(CAMPAIGN_ID))
                .thenReturn(Optional.of(budget("1000.00", "950.00")));

        BudgetResponse r = service.getBudget(CAMPAIGN_ID);

        assertThat(r.remainingBudget()).isEqualByComparingTo("950.00");
        assertThat(r.totalCommissions()).isEqualByComparingTo("50.00");
    }

    @Test
    void getBudget_otherAdvertiser_403() {
        authenticate("other@example.com");
        when(profileApi.findAdvertiserIdByEmail("other@example.com")).thenReturn(Optional.of(999L));
        when(offerApi.getCampaign(CAMPAIGN_ID)).thenReturn(Optional.of(campaign()));

        assertThatThrownBy(() -> service.getBudget(CAMPAIGN_ID))
                .isInstanceOf(AccessDeniedException.class);
    }
}
