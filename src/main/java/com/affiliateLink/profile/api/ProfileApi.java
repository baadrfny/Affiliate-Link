package com.affiliateLink.profile.api;

import java.util.List;
import java.util.Optional;


public interface ProfileApi {

    boolean advertiserExists(Long advertiserId);

    Optional<Long> findAdvertiserIdByEmail(String email);

    boolean isAdvertiserActive(Long advertiserId);

    List<PublisherContact> findActivePublishers();

    Optional<PublisherInfo> getPublisher(Long publisherId);

    Optional<PublisherInfo> getPublisherByEmail(String email);
}
