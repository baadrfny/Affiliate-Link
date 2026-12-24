package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.BudgetResponse;
import com.affiliateLink.affiliate.service.BudgetService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/campaigns/{campaignId}/budget")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public BudgetResponse get(@PathVariable Long campaignId) {
        return budgetService.getBudget(campaignId);
    }
}
