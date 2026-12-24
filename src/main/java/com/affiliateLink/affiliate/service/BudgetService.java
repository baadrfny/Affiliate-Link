package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.BudgetResponse;
import com.affiliateLink.affiliate.entity.Budget;
import com.affiliateLink.affiliate.repository.BudgetRepository;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.BudgetUpdated;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class BudgetService {

    private static final Logger log = LoggerFactory.getLogger(BudgetService.class);

    private final BudgetRepository budgetRepository;
    private final OfferApi offerApi;
    private final ProfileApi profileApi;
    private final ApplicationEventPublisher events;

    public BudgetService(BudgetRepository budgetRepository, OfferApi offerApi,
                         ProfileApi profileApi, ApplicationEventPublisher events) {
        this.budgetRepository = budgetRepository;
        this.offerApi = offerApi;
        this.profileApi = profileApi;
        this.events = events;
    }

    /**
     * Reserves the amount of a commission. Must run inside the caller's transaction
     * (postback / click): the row lock is held until that transaction ends, so the
     * conversion, the commission and the reservation commit or roll back together.
     * 409 if the remaining budget is insufficient (the caller then creates nothing).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal reserve(Long campaignId, BigDecimal amount) {
        Budget budget = lockBudget(campaignId);
        budget.reserve(amount);                      // 409 if not enough

        BigDecimal remaining = budget.getRemainingBudget();
        events.publishEvent(new BudgetUpdated(campaignId, remaining));

        log.info("Budget reserved: campaign={}, amount={}, remaining={}", campaignId, amount, remaining);
        return remaining;
    }

    /**
     * Same as {@link #reserve} but returns false instead of throwing when the remaining
     * budget is insufficient. Used by the CPC click flow, where the redirection must stay
     * a 302 even when no commission can be created. Throwing a RuntimeException through
     * this transactional proxy would mark the caller's transaction rollback-only and the
     * click itself would be lost.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryReserve(Long campaignId, BigDecimal amount) {
        Budget budget = lockBudget(campaignId);
        if (!budget.canReserve(amount)) {
            log.info("Budget insufficient: campaign={}, amount={}, remaining={}",
                    campaignId, amount, budget.getRemainingBudget());
            return false;
        }
        budget.reserve(amount);

        BigDecimal remaining = budget.getRemainingBudget();
        events.publishEvent(new BudgetUpdated(campaignId, remaining));

        log.info("Budget reserved: campaign={}, amount={}, remaining={}", campaignId, amount, remaining);
        return true;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal release(Long campaignId, BigDecimal amount) {

        Budget budget = lockBudget(campaignId);

        budget.release(amount);

        BigDecimal remaining = budget.getRemainingBudget();

        events.publishEvent(
                new BudgetUpdated(campaignId, remaining)
        );

        log.info(
                "Budget released: campaign={}, amount={}, remaining={}",
                campaignId, amount, remaining
        );

        return remaining;
    }

    /** Remaining budget and total commissions, for the advertiser who owns the campaign. */
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADVERTISER')")
    public BudgetResponse getBudget(Long campaignId) {
        CampaignInfo campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + campaignId));

        if (!currentAdvertiserId().equals(campaign.advertiserId())) {
            throw new AccessDeniedException("Campaign does not belong to this advertiser");
        }

        return budgetRepository.findById(campaignId)
                .map(b -> new BudgetResponse(campaignId, b.getTotalBudget(),
                        b.getRemainingBudget(), b.committedAmount()))
                // no participation yet -> budget not created, nothing committed
                .orElseGet(() -> new BudgetResponse(campaignId, campaign.budget(),
                        campaign.budget(), BigDecimal.ZERO.setScale(2)));
    }

    private Budget lockBudget(Long campaignId) {
        return budgetRepository.findByCampaignIdForUpdate(campaignId)
                .orElseGet(() -> {
                    // first reservation of this campaign: total read once from offer's public API
                    CampaignInfo campaign = offerApi.getCampaign(campaignId)
                            .orElseThrow(() -> new ResourceNotFoundException(
                                    "Campaign not found with id: " + campaignId));
                    budgetRepository.insertIfAbsent(campaignId, campaign.budget());
                    return budgetRepository.findByCampaignIdForUpdate(campaignId)
                            .orElseThrow(() -> new IllegalStateException(
                                    "Budget missing after creation for campaign " + campaignId));
                });
    }

    private Long currentAdvertiserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authenticated advertiser required");
        }
        return profileApi.findAdvertiserIdByEmail(auth.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated advertiser not found"));
    }
}
