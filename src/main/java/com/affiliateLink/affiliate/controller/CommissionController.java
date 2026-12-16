package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.CommissionDecisionRequest;
import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.service.CommissionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/commissions")
public class CommissionController {

    private final CommissionService commissionService;

    public CommissionController(CommissionService commissionService) {
        this.commissionService = commissionService;
    }

    @PatchMapping("/{id}")
    public ResponseEntity<CommissionResponse> decide(
            @PathVariable Long id,
            @Valid @RequestBody CommissionDecisionRequest request
    ) {
        CommissionResponse response = commissionService.decide(id, request);
        return ResponseEntity.ok(response);
    }
}
