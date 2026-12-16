package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PublisherDashboardItem;
import com.affiliateLink.affiliate.dto.RefusedCommissionItem;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.PublisherDashboardRepository;
import com.affiliateLink.common.PageResponse;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import com.affiliateLink.profile.api.PublisherInfo;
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
public class PublisherDashboardService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final PublisherDashboardRepository repository;
    private final OfferApi offerApi;
    private final ProfileApi profileApi;

    public PublisherDashboardService(PublisherDashboardRepository repository,
                                     OfferApi offerApi,
                                     ProfileApi profileApi) {
        this.repository = repository;
        this.offerApi = offerApi;
        this.profileApi = profileApi;
    }

    @PreAuthorize("hasRole('PUBLISHER')")
    public PageResponse<PublisherDashboardItem> getDashboard(Long publisherId, int page, int size) {

        // A publisher only sees his own data: another publisher's id -> 403.
        Long currentPublisherId = currentPublisher().id();
        if (!currentPublisherId.equals(publisherId)) {
            throw new AccessDeniedException("You can only view your own performance");
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Page<Participation> participations = repository.findByPublisherId(
                currentPublisherId,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "joinedAt")));

        if (participations.isEmpty()) {
            return new PageResponse<>(List.of(), participations.getNumber(), participations.getSize(),
                    participations.getTotalElements(), participations.getTotalPages());
        }

        List<Long> participationIds = participations.getContent().stream()
                .map(Participation::getId).toList();
        List<Long> campaignIds = participations.getContent().stream()
                .map(Participation::getCampaignId).toList();

        // ---- 5 aggregation queries for the whole page (no N+1) ----
        Map<Long, String> trackingCodes = new HashMap<>();
        for (Object[] r : repository.findLinks(participationIds)) {
            trackingCodes.put(((Number) r[0]).longValue(), (String) r[1]);
        }

        Map<Long, long[]> clicks = new HashMap<>();      // [0] billable, [1] non billable
        for (Object[] r : repository.countClicks(participationIds)) {
            long[] counters = clicks.computeIfAbsent(((Number) r[0]).longValue(), k -> new long[2]);
            boolean billable = (Boolean) r[1];
            counters[billable ? 0 : 1] = ((Number) r[2]).longValue();
        }

        Map<Long, Long> conversions = new HashMap<>();
        for (Object[] r : repository.countConversions(participationIds)) {
            conversions.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue());
        }

        Map<Long, Map<CommissionStatus, BigDecimal>> amounts = new HashMap<>();
        for (Object[] r : repository.sumCommissionsByStatus(currentPublisherId, campaignIds)) {
            amounts.computeIfAbsent(((Number) r[0]).longValue(), k -> new EnumMap<>(CommissionStatus.class))
                    .put((CommissionStatus) r[1], (BigDecimal) r[3]);
        }

        Map<Long, List<RefusedCommissionItem>> refused = repository
                .findByStatus(currentPublisherId, campaignIds, CommissionStatus.REFUSEE)
                .stream()
                .collect(Collectors.groupingBy(Commission::getCampaignId,
                        Collectors.mapping(c -> new RefusedCommissionItem(
                                        c.getId(), c.getAmount(), c.getReason(), c.getCreatedAt()),
                                Collectors.toList())));

        // ---- assemble ----
        Page<PublisherDashboardItem> result = participations.map(p -> {
            long[] c = clicks.getOrDefault(p.getId(), new long[2]);
            Map<CommissionStatus, BigDecimal> byStatus =
                    amounts.getOrDefault(p.getCampaignId(), Map.of());

            BigDecimal pending = scale(byStatus.get(CommissionStatus.EN_ATTENTE));
            BigDecimal validated = scale(byStatus.get(CommissionStatus.VALIDEE));

            String campaignName = offerApi.getCampaign(p.getCampaignId())
                    .map(CampaignInfo::name).orElse(null);

            return new PublisherDashboardItem(
                    p.getId(),
                    p.getCampaignId(),
                    campaignName,
                    p.getStatus(),
                    trackingCodes.get(p.getId()),
                    c[0],
                    c[1],
                    conversions.getOrDefault(p.getId(), 0L),
                    pending,
                    validated,
                    pending.add(validated),
                    refused.getOrDefault(p.getCampaignId(), List.of()));
        });

        return PageResponse.from(result);
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2);
    }

    private PublisherInfo currentPublisher() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authenticated publisher required");
        }

        return profileApi.getPublisherByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated publisher not found"));
    }
}