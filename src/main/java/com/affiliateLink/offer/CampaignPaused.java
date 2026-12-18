package com.affiliateLink.offer;

/**
 * Public event of the offer module, published whenever a campaign is paused
 * or ended/archived so other modules (like affiliate) can react asynchronously.
 */
public record CampaignPaused(Long campaignId) {
}