package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.CommissionDecisionRequest;
import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.common.BadRequestException;
import com.affiliateLink.common.ConflictException;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommissionServiceTest {

    private static final String ADVERTISER_EMAIL = "owner@example.com";
    private static final Long OWNER_ID = 20L;
    private static final Long OTHER_ADVERTISER_ID = 99L;
    private static final Long COMMISSION_ID = 7L;
    private static final Long CAMPAIGN_ID = 1L;
    private static final Long PUBLISHER_ID = 5L;
    private static final BigDecimal AMOUNT = new BigDecimal("50.00");

    @Mock
    private CommissionRepository commissionRepository;

    @Mock
    private BudgetService budgetService;

    @Mock
    private OfferApi offerApi;

    @Mock
    private ProfileApi profileApi;

    @Mock
    private AffiliateMetrics affiliateMetrics;

    @InjectMocks
    private CommissionService commissionService;

    @BeforeEach
    void authenticateAdvertiser() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        ADVERTISER_EMAIL,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADVERTISER"))
                )
        );
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private Commission pendingCommission() {
        Commission commission = new Commission(10L, CAMPAIGN_ID, PUBLISHER_ID, AMOUNT);
        ReflectionTestUtils.setField(commission, "id", COMMISSION_ID);
        return commission;
    }

    private CampaignInfo campaignOwnedBy(Long advertiserId) {
        return new CampaignInfo(
                CAMPAIGN_ID,
                10L,
                advertiserId,
                "Test campaign",
                LocalDate.now(),
                LocalDate.now().plusDays(30),
                new BigDecimal("1000"),
                "CPA_FIXED",
                AMOUNT,
                "ACTIVE",
                "https://advertiser.example/landing"
        );
    }

    private void givenCommissionOwnedBy(Long advertiserId, Commission commission) {
        when(profileApi.findAdvertiserIdByEmail(ADVERTISER_EMAIL))
                .thenReturn(Optional.of(OWNER_ID));
        when(commissionRepository.findByIdForUpdate(COMMISSION_ID))
                .thenReturn(Optional.of(commission));
        when(offerApi.getCampaign(CAMPAIGN_ID))
                .thenReturn(Optional.of(campaignOwnedBy(advertiserId)));
        lenient().when(commissionRepository.save(any(Commission.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldValidatePendingCommission() {

        Commission commission = pendingCommission();
        givenCommissionOwnedBy(OWNER_ID, commission);

        CommissionResponse response = commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("VALIDER", null)
        );

        assertThat(response.status()).isEqualTo(CommissionStatus.VALIDEE);
        assertThat(response.reason()).isNull();
        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.VALIDEE);

        verify(commissionRepository).save(commission);
        verify(budgetService, never()).release(any(), any());
    }

    @Test
    void shouldRefusePendingCommissionAndReleaseBudget() {

        Commission commission = pendingCommission();
        givenCommissionOwnedBy(OWNER_ID, commission);

        CommissionResponse response = commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("REFUSER", "  Vente annulee  ")
        );

        assertThat(response.status()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(response.reason()).isEqualTo("Vente annulee");

        verify(budgetService).release(CAMPAIGN_ID, AMOUNT);
        verify(commissionRepository).save(commission);
    }

    @Test
    void shouldRejectRefusalWithoutReason() {

        Commission commission = pendingCommission();
        givenCommissionOwnedBy(OWNER_ID, commission);

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("REFUSER", "   ")
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Refusal reason is required");

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        verify(budgetService, never()).release(any(), any());
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void shouldRejectUnknownDecision() {

        Commission commission = pendingCommission();
        givenCommissionOwnedBy(OWNER_ID, commission);

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("ANNULER", null)
        ))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Decision must be VALIDER or REFUSER");

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        verify(budgetService, never()).release(any(), any());
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void shouldRejectDecisionFromAnotherAdvertiser() {

        Commission commission = pendingCommission();
        givenCommissionOwnedBy(OTHER_ADVERTISER_ID, commission);

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("VALIDER", null)
        ))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.EN_ATTENTE);
        verify(budgetService, never()).release(any(), any());
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void shouldRejectSecondDecisionOnValidatedCommission() {

        Commission commission = pendingCommission();
        commission.validate();
        givenCommissionOwnedBy(OWNER_ID, commission);

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("REFUSER", "Vente annulee")
        ))
                .isInstanceOf(ConflictException.class);

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.VALIDEE);
        verify(budgetService, never()).release(any(), any());
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void shouldRejectSecondDecisionOnRefusedCommission() {

        Commission commission = pendingCommission();
        commission.refuse("Vente annulee");
        givenCommissionOwnedBy(OWNER_ID, commission);

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("VALIDER", null)
        ))
                .isInstanceOf(ConflictException.class);

        assertThat(commission.getStatus()).isEqualTo(CommissionStatus.REFUSEE);
        assertThat(commission.getReason()).isEqualTo("Vente annulee");
        verify(budgetService, never()).release(any(), any());
        verify(commissionRepository, never()).save(any());
    }

    @Test
    void shouldRejectUnknownCommission() {

        when(profileApi.findAdvertiserIdByEmail(ADVERTISER_EMAIL))
                .thenReturn(Optional.of(OWNER_ID));
        when(commissionRepository.findByIdForUpdate(COMMISSION_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("VALIDER", null)
        ))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldRejectUnknownAuthenticatedAdvertiser() {

        when(profileApi.findAdvertiserIdByEmail(ADVERTISER_EMAIL))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("VALIDER", null)
        ))
                .isInstanceOf(AccessDeniedException.class);

        verify(commissionRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void shouldRejectMissingAuthentication() {

        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest("VALIDER", null)
        ))
                .isInstanceOf(AccessDeniedException.class);

        verify(commissionRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void shouldRejectMissingDecision() {

        assertThatThrownBy(() -> commissionService.decide(
                COMMISSION_ID,
                new CommissionDecisionRequest(" ", null)
        ))
                .isInstanceOf(BadRequestException.class);

        verify(commissionRepository, never()).findByIdForUpdate(any());
    }
}
