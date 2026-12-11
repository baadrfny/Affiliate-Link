package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.service.ParticipationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/campaigns")
public class ParticipationController {

    private static final Logger log = LoggerFactory.getLogger(ParticipationController.class);

    private final ParticipationService participationService;

    public ParticipationController(ParticipationService participationService) {
        this.participationService = participationService;
    }

    @PostMapping("/{campaignId}/participations")
    public ResponseEntity<ParticipationResponse> joinCampaign(@PathVariable Long campaignId) {
        log.debug("POST /api/campaigns/{}/participations", campaignId);
        return new ResponseEntity<>(
                participationService.joinCampaign(campaignId), HttpStatus.CREATED);
    }
}
