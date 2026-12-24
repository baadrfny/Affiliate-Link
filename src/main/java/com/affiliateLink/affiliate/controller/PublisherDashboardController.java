package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.PublisherDashboardItem;
import com.affiliateLink.affiliate.service.PublisherDashboardService;
import com.affiliateLink.common.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/publishers/{publisherId}/dashboard")
public class PublisherDashboardController {

    private final PublisherDashboardService dashboardService;

    public PublisherDashboardController(PublisherDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public PageResponse<PublisherDashboardItem> get(
            @PathVariable Long publisherId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return dashboardService.getDashboard(publisherId, page, size);
    }
}