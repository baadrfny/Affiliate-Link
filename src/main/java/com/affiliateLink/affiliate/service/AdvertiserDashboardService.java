package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.AdvertiserDashboardItem;
import com.affiliateLink.affiliate.dto.RefusedCommissionItem;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.repository.AdvertiserDashboardRepository;
import com.affiliateLink.common.PageResponse;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AdvertiserDashboardService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final AdvertiserDashboardRepository repository;
    private final OfferApi offerApi;
    private final ProfileApi profileApi;

    public AdvertiserDashboardService(AdvertiserDashboardRepository repository,
                                      OfferApi offerApi,
                                      ProfileApi profileApi) {
        this.repository = repository;
        this.offerApi = offerApi;
        this.profileApi = profileApi;
    }

    /** All campaigns of the advertiser, one page at a time. */
    @PreAuthorize("hasRole('ADVERTISER')")
    public PageResponse<AdvertiserDashboardItem> getDashboard(Long advertiserId, int page, int size) {

        Long currentAdvertiserId = currentAdvertiserId();
        if (!currentAdvertiserId.equals(advertiserId)) {
            throw new AccessDeniedException("You can only view your own performance");
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Page<CampaignInfo> campaigns = offerApi.findCampaignsByAdvertiser(
                currentAdvertiserId,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "id")));

        return new PageResponse<>(
                buildItems(campaigns.getContent()),
                campaigns.getNumber(),
                campaigns.getSize(),
                campaigns.getTotalElements(),
                campaigns.getTotalPages());
    }

    /** One campaign. 404 if unknown, 403 if it belongs to another advertiser. */
    @PreAuthorize("hasRole('ADVERTISER')")
    public AdvertiserDashboardItem getCampaignDashboard(Long campaignId) {

        Long currentAdvertiserId = currentAdvertiserId();

        CampaignInfo campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + campaignId));

        if (!currentAdvertiserId.equals(campaign.advertiserId())) {
            throw new AccessDeniedException("Campaign does not belong to this advertiser");
        }

        return buildItems(List.of(campaign)).get(0);
    }

    // ------------------------------------------------------------------

    private List<AdvertiserDashboardItem> buildItems(List<CampaignInfo> campaigns) {
        if (campaigns.isEmpty()) {
            return List.of();
        }

        List<Long> campaignIds = campaigns.stream().map(CampaignInfo::id).toList();

        // ---- 4 aggregation queries for the whole page (no N+1) ----
        Map<Long, long[]> clicks = new HashMap<>();   // [0] billable, [1] non billable
        for (Object[] r : repository.countClicks(campaignIds)) {
            long[] counters = clicks.computeIfAbsent(((Number) r[0]).longValue(), k -> new long[2]);
            boolean billable = (Boolean) r[1];
            counters[billable ? 0 : 1] = ((Number) r[2]).longValue();
        }

        Map<Long, Long> conversions = new HashMap<>();
        for (Object[] r : repository.countConversions(campaignIds)) {
            conversions.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue());
        }

        Map<Long, Map<CommissionStatus, BigDecimal>> amounts = new HashMap<>();
        for (Object[] r : repository.sumCommissionsByStatus(campaignIds)) {
            amounts.computeIfAbsent(((Number) r[0]).longValue(), k -> new EnumMap<>(CommissionStatus.class))
                    .put((CommissionStatus) r[1], (BigDecimal) r[2]);
        }

        Map<Long, List<RefusedCommissionItem>> refused = repository
                .findByStatus(campaignIds, CommissionStatus.REFUSEE)
                .stream()
                .collect(Collectors.groupingBy(Commission::getCampaignId,
                        Collectors.mapping(c -> new RefusedCommissionItem(
                                        c.getId(), c.getAmount(), c.getReason(), c.getCreatedAt()),
                                Collectors.toList())));

        // ---- assemble ----
        return campaigns.stream().map(c -> {
            long[] clickCounters = clicks.getOrDefault(c.id(), new long[2]);
            Map<CommissionStatus, BigDecimal> byStatus = amounts.getOrDefault(c.id(), Map.of());

            BigDecimal pending = scale(byStatus.get(CommissionStatus.EN_ATTENTE));
            BigDecimal validated = scale(byStatus.get(CommissionStatus.VALIDEE));
            BigDecimal committed = pending.add(validated);
            BigDecimal total = scale(c.budget());

            return new AdvertiserDashboardItem(
                    c.id(),
                    c.name(),
                    c.status(),
                    c.payoutModel(),
                    clickCounters[0],
                    clickCounters[1],
                    conversions.getOrDefault(c.id(), 0L),
                    pending,
                    validated,
                    committed,
                    total,
                    committed,
                    total.subtract(committed),
                    refused.getOrDefault(c.id(), List.of()));
        }).toList();
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2);
    }

    private Long currentAdvertiserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authenticated advertiser required");
        }

        return profileApi.findAdvertiserIdByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated advertiser not found"));
    }
}