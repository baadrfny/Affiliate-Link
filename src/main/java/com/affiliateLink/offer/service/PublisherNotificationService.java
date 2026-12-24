package com.affiliateLink.offer.service;

import com.affiliateLink.profile.api.ProfileApi;
import com.affiliateLink.profile.api.PublisherContact;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
class PublisherNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PublisherNotificationService.class);

    private final ProfileApi profileApi;

    PublisherNotificationService(ProfileApi profileApi) {
        this.profileApi = profileApi;
    }

    void notifyCampaignsPaused(Long advertiserId, List<String> offerTitles) {
        List<PublisherContact> publishers = profileApi.findActivePublishers();
        log.debug("Notifying {} publisher(s) about advertiser {}", publishers.size(), advertiserId);

        for (PublisherContact publisher : publishers) {
            log.info("Campaigns paused notification skipped (mail disabled) for publisher id={} and advertiser {}",
                    publisher.id(), advertiserId);
        }

        log.info("Notification finished for advertiser {} ({} publisher(s) processed)",
                advertiserId, publishers.size());
    }
}