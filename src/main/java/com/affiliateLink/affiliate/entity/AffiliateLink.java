package com.affiliateLink.affiliate.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "affiliate_links")
public class AffiliateLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "participation_id", nullable = false, unique = true)
    private Long participationId;

    @Column(name = "tracking_code", nullable = false, unique = true, length = 64)
    private String trackingCode;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected AffiliateLink() {}

    public AffiliateLink(Long participationId, String trackingCode) {
        this.participationId = participationId;
        this.trackingCode = trackingCode;
    }

    public Long getId() { return id; }
    public Long getParticipationId() { return participationId; }
    public String getTrackingCode() { return trackingCode; }
    public boolean isActive() { return active; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setActive(boolean active) {
        this.active = active;
    }

}
