package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.AdvertiserDashboardItem;
import com.affiliateLink.affiliate.service.AdvertiserDashboardService;
import com.affiliateLink.common.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdvertiserDashboardController {

    private final AdvertiserDashboardService dashboardService;

    public AdvertiserDashboardController(AdvertiserDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /** All campaigns of the advertiser (paginated). */
    @GetMapping("/api/advertisers/{advertiserId}/dashboard")
    public PageResponse<AdvertiserDashboardItem> dashboard(
            @PathVariable Long advertiserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return dashboardService.getDashboard(advertiserId, page, size);
    }

    /** One campaign. 403 if it belongs to another advertiser. */
    @GetMapping("/api/campaigns/{campaignId}/dashboard")
    public AdvertiserDashboardItem campaignDashboard(@PathVariable Long campaignId) {
        return dashboardService.getCampaignDashboard(campaignId);
    }
}