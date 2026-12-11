package com.affiliateLink.affiliate.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "affiliate_conversions")
public class Conversion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "click_id", nullable = false, updatable = false)
    private UUID clickId;

    @Column(name = "advertiser_id", nullable = false, updatable = false)
    private Long advertiserId;

    @Column(name = "external_conversion_id", nullable = false, updatable = false)
    private String externalConversionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 20)
    private ConversionType type;

    @Column(name = "conversion_value", nullable = false)
    private BigDecimal conversionValue = BigDecimal.ZERO;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "converted_at", nullable = false, updatable = false)
    private LocalDateTime convertedAt = LocalDateTime.now();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Conversion() {}

    public Conversion(UUID clickId, Long advertiserId,
                      String externalConversionId, ConversionType type) {
        this.clickId = clickId;
        this.advertiserId = advertiserId;
        this.externalConversionId = externalConversionId;
        this.type = type;
    }

    public Long getId() { return id; }
    public UUID getClickId() { return clickId; }
    public Long getAdvertiserId() { return advertiserId; }
    public String getExternalConversionId() { return externalConversionId; }
    public ConversionType getType() { return type; }
    public BigDecimal getConversionValue() { return conversionValue; }
    public String getStatus() { return status; }
    public LocalDateTime getConvertedAt() { return convertedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}