package com.affiliateLink.affiliate.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "affiliate_participations",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_participation_campaign_publisher",
                columnNames = {"campaign_id", "publisher_id"}
        )
)
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "publisher_id", nullable = false)
    private Long publisherId;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "joined_at", nullable = false)
    private LocalDateTime joinedAt = LocalDateTime.now();

    protected Participation() {}

    public Participation(Long campaignId, Long publisherId) {
        this.campaignId = campaignId;
        this.publisherId = publisherId;
    }

    public Long getId() { return id; }
    public Long getCampaignId() { return campaignId; }
    public Long getPublisherId() { return publisherId; }
    public String getStatus() { return status; }
    public LocalDateTime getJoinedAt() { return joinedAt; }

    public void deactivate() {
        this.status = "INACTIVE";
    }
}