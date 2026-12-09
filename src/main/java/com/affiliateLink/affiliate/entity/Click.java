package com.affiliateLink.affiliate.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "affiliate_clicks")
public class Click {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "affiliate_link_id", nullable = false)
    private Long affiliateLinkId;

    @Column(name = "ip_hash", nullable = false, length = 64)
    private String ipHash;

    @Column(name = "clicked_at", nullable = false)
    private LocalDateTime clickedAt;

    @Column(name = "is_billable", nullable = false)
    private boolean billable;

    protected Click() {}

    public Click(Long affiliateLinkId, String ipHash, boolean billable) {
        this.id = UUID.randomUUID();
        this.affiliateLinkId = affiliateLinkId;
        this.ipHash = ipHash;
        this.clickedAt = LocalDateTime.now();
        this.billable = billable;
    }

    public UUID getId() { return id; }
    public Long getAffiliateLinkId() { return affiliateLinkId; }
    public String getIpHash() { return ipHash; }
    public LocalDateTime getClickedAt() { return clickedAt; }
    public boolean isBillable() { return billable; }
}