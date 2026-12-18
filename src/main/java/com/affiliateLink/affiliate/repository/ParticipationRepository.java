package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Participation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParticipationRepository extends JpaRepository<Participation, Long> {

    boolean existsByCampaignIdAndPublisherId(Long campaignId, Long publisherId);

    boolean existsByCampaignId(Long campaignId);

    boolean existsByIdAndStatus(Long id, String status);

    List<Participation> findByCampaignId(Long campaignId);

}
