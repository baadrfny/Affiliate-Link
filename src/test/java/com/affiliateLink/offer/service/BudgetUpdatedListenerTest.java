package com.affiliateLink.offer.service;

import com.affiliateLink.offer.BudgetUpdated;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BudgetUpdatedListenerTest {

    @Mock
    private CampaignService campaignService;

    @InjectMocks
    private BudgetUpdatedListener listener;

    @Test
    void shouldPauseCampaignWhenRemainingBudgetIsZero() {
        // Given
        BudgetUpdated event = new BudgetUpdated(1L, BigDecimal.ZERO);

        // When
        listener.onBudgetUpdated(event);

        // Then
        verify(campaignService).pauseCampaignIfBudgetDepleted(1L);
    }

    @Test
    void shouldNotPauseCampaignWhenRemainingBudgetIsPositive() {
        // Given
        BudgetUpdated event = new BudgetUpdated(1L, new BigDecimal("50.00"));

        // When
        listener.onBudgetUpdated(event);

        // Then
        verify(campaignService, never()).pauseCampaignIfBudgetDepleted(anyLong());
    }
}