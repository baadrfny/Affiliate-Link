package com.affiliateLink.affiliate.entity;

import com.affiliateLink.common.BadRequestException;
import com.affiliateLink.common.ConflictException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "affiliate_commissions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_commission_conversion",
                        columnNames = "conversion_id"
                ),
                @UniqueConstraint(
                        name = "uk_commission_click",
                        columnNames = "click_id"
                )
        }
)
public class Commission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversion_id", unique = true)
    private Long conversionId;

    @Column(name = "click_id", unique = true)
    private UUID clickId;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "publisher_id", nullable = false)
    private Long publisherId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CommissionStatus status = CommissionStatus.EN_ATTENTE;

    @Column(length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Commission() {}

    public Commission(
            Long conversionId,
            Long campaignId,
            Long publisherId,
            BigDecimal amount
    ) {
        this.conversionId = conversionId;
        this.campaignId = campaignId;
        this.publisherId = publisherId;
        this.amount = amount;
        this.status = CommissionStatus.EN_ATTENTE;
    }

    public Commission(
            UUID clickId,
            Long campaignId,
            Long publisherId,
            BigDecimal amount
    ) {
        this.clickId = clickId;
        this.campaignId = campaignId;
        this.publisherId = publisherId;
        this.amount = amount;
        this.status = CommissionStatus.EN_ATTENTE;
    }

    public Long getId() {
        return id;
    }

    public Long getConversionId() {
        return conversionId;
    }

    public UUID getClickId() {
        return clickId;
    }

    public Long getCampaignId() {
        return campaignId;
    }

    public Long getPublisherId() {
        return publisherId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CommissionStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }


    public void validate() {
        if (this.status != CommissionStatus.EN_ATTENTE) {
            throw new ConflictException("Commission has already been processed");
        }

        this.status = CommissionStatus.VALIDEE;
        this.reason = null;
    }

    public void refuse(String reason) {
        if (this.status != CommissionStatus.EN_ATTENTE) {
            throw new ConflictException("Commission has already been processed");
        }

        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Refusal reason is required");
        }

        this.status = CommissionStatus.REFUSEE;
        this.reason = reason.trim();
    }
}