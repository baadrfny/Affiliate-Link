package com.affiliateLink.profile.internal.service;

import com.affiliateLink.common.EmailAlreadyExistsException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.internal.dto.PublisherRequest;
import com.affiliateLink.profile.internal.dto.PublisherResponse;
import com.affiliateLink.profile.internal.entity.Publisher;
import com.affiliateLink.profile.mapper.PublisherMapper;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.repository.PublisherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import com.affiliateLink.profile.internal.entity.enums.Role;
import org.springframework.security.crypto.password.PasswordEncoder;

@Service
@Transactional(readOnly = true)
public class PublisherService {

    private static final Logger log = LoggerFactory.getLogger(PublisherService.class);

    private final PublisherRepository publisherRepository;
    private final ProfileRepository profileRepository;
    private final PublisherMapper publisherMapper;
    private final PasswordEncoder passwordEncoder;

    public PublisherService(PublisherRepository publisherRepository,
                            ProfileRepository profileRepository,
                            PublisherMapper publisherMapper,
                            PasswordEncoder passwordEncoder) {
        this.publisherRepository = publisherRepository;
        this.profileRepository = profileRepository;
        this.publisherMapper = publisherMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public PublisherResponse createPublisher(PublisherRequest request) {

        if (profileRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyExistsException("Email already exists");
        }

        Publisher publisher = publisherMapper.toEntity(request);

        publisher.setPassword(passwordEncoder.encode(request.password()));

        publisher.setRole(Role.PUBLISHER);

        Publisher saved = publisherRepository.save(publisher);

        log.info("Publisher created: id={}", saved.getId());

        return publisherMapper.toResponse(saved);
    }


    public PublisherResponse getPublisherById(Long id) {
        log.debug("Reading publisher {}", id);
        Publisher publisher = publisherRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Publisher not found with id: " + id));
        return publisherMapper.toResponse(publisher);
    }

    public List<PublisherResponse> getAllPublisher() {
        log.debug("Reading all publishers");
        return publisherMapper.toResponses(publisherRepository.findAll());
    }
}
