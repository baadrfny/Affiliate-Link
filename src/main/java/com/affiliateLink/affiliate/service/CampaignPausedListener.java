package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.offer.CampaignPaused;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
class CampaignPausedListener {

    private static final Logger log = LoggerFactory.getLogger(CampaignPausedListener.class);

    private final ParticipationRepository participationRepository;
    private final AffiliateLinkRepository affiliateLinkRepository;

    CampaignPausedListener(ParticipationRepository participationRepository,
                           AffiliateLinkRepository affiliateLinkRepository) {
        this.participationRepository = participationRepository;
        this.affiliateLinkRepository = affiliateLinkRepository;
    }

    @ApplicationModuleListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void onCampaignPaused(CampaignPaused event) {
        List<Participation> participations = participationRepository.findByCampaignId(event.campaignId());
        if (participations.isEmpty()) {
            log.debug("No participations found for campaign {}", event.campaignId());
            return;
        }

        for (Participation participation : participations) {
            participation.deactivate();
            affiliateLinkRepository.findByParticipationId(participation.getId())
                    .ifPresent(link -> link.setActive(false));
        }

        participationRepository.saveAll(participations);
        log.info("Deactivated {} participation(s) for campaign {}",
                participations.size(), event.campaignId());
    }
}