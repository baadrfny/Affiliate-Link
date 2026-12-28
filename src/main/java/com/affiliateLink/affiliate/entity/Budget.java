package com.affiliateLink.affiliate.entity;

import com.affiliateLink.common.ConflictException;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "affiliate_budgets")
public class Budget {

    @Id
    @Column(name = "campaign_id", nullable = false, updatable = false)
    private Long campaignId;

    @Column(name = "total_budget", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal totalBudget;

    @Column(name = "remaining_budget", nullable = false, precision = 15, scale = 2)
    private BigDecimal remainingBudget;

    protected Budget() {}

    /** Deducts amount from the remaining budget; 409 if not enough is left. */
    public void reserve(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount to reserve must be positive");
        }
        if (remainingBudget.compareTo(amount) < 0) {
            throw new ConflictException("Insufficient remaining campaign budget");
        }
        //subtract
        remainingBudget = remainingBudget.subtract(amount);
    }

    /** True if amount can still be deducted without exceeding the budget. */
    public boolean canReserve(BigDecimal amount) {
        return amount != null && amount.signum() > 0 && remainingBudget.compareTo(amount) >= 0;
    }

    public BigDecimal committedAmount() {
        return totalBudget.subtract(remainingBudget);
    }

    public Long getCampaignId() { return campaignId; }
    public BigDecimal getTotalBudget() { return totalBudget; }
    public BigDecimal getRemainingBudget() { return remainingBudget; }



    public void release(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Amount to release must be positive"
            );
        }

        BigDecimal newRemaining = remainingBudget.add(amount);

        if (newRemaining.compareTo(totalBudget) > 0) {
            throw new IllegalStateException(
                    "Released amount exceeds total campaign budget"
            );
        }

        remainingBudget = newRemaining;
    }
}
