package com.affiliateLink.profile.internal.service;

import com.affiliateLink.profile.api.ProfileApi;
import com.affiliateLink.profile.api.PublisherContact;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.internal.entity.enumStatus.status;
import com.affiliateLink.profile.mapper.PublisherMapper;
import com.affiliateLink.profile.internal.repository.AdvertiserRepository;
import com.affiliateLink.profile.internal.repository.PublisherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import com.affiliateLink.profile.api.PublisherInfo;
@Service
@Transactional(readOnly = true)
class ProfileApiService implements ProfileApi {

    private static final Logger log = LoggerFactory.getLogger(ProfileApiService.class);

    private final AdvertiserRepository advertiserRepository;
    private final PublisherRepository publisherRepository;
    private final PublisherMapper publisherMapper;

    ProfileApiService(AdvertiserRepository advertiserRepository,
                      PublisherRepository publisherRepository,
                      PublisherMapper publisherMapper) {
        this.advertiserRepository = advertiserRepository;
        this.publisherRepository = publisherRepository;
        this.publisherMapper = publisherMapper;
    }

    @Override
    public boolean advertiserExists(Long advertiserId) {
        log.debug("ProfileApi: does advertiser {} exist?", advertiserId);
        return advertiserRepository.existsById(advertiserId);
    }

    @Override
    public Optional<Long> findAdvertiserIdByEmail(String email) {
        log.debug("ProfileApi: resolving advertiser id from email");
        return advertiserRepository.findByEmail(email).map(Advertiser::getId);
    }

    @Override
    public boolean isAdvertiserActive(Long advertiserId) {
        log.debug("ProfileApi: is advertiser {} active?", advertiserId);
        return advertiserRepository.findById(advertiserId)
                .map(advertiser -> advertiser.getStatu() == status.ACTIVE)
                .orElse(false);
    }

    @Override
    public List<PublisherContact> findActivePublishers() {
        List<Publisher> activePublishers = publisherRepository.findByStatu(status.ACTIVE);
        log.debug("ProfileApi: {} active publisher(s) found", activePublishers.size());
        return publisherMapper.toContacts(activePublishers);
    }

    @Override
    public Optional<PublisherInfo> getPublisher(Long publisherId) {
        return publisherRepository.findById(publisherId)
                .map(publisher -> new PublisherInfo(
                        publisher.getId(),
                        publisher.getStatu().name()
                ));
    }



    @Override
    public Optional<PublisherInfo> getPublisherByEmail(String email) {
        log.debug("ProfileApi: resolving publisher from email");

        return publisherRepository.findByEmail(email)
                .map(publisher -> new PublisherInfo(
                        publisher.getId(),
                        publisher.getStatu().name()
                ));
    }


}
