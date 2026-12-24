-- US4: budget of a campaign, owned by the affiliate module.
-- remaining_budget = total_budget - (PENDING + VALIDATED commissions).
CREATE TABLE affiliate_budgets (
                                   campaign_id      BIGINT        PRIMARY KEY,
                                   total_budget     NUMERIC(15,2) NOT NULL,
                                   remaining_budget NUMERIC(15,2) NOT NULL,

                                   CONSTRAINT fk_budgets_campaign
                                       FOREIGN KEY (campaign_id) REFERENCES offer_campaigns(id),
                                   CONSTRAINT chk_budget_total     CHECK (total_budget > 0),
                                   CONSTRAINT chk_budget_remaining CHECK (remaining_budget >= 0 AND remaining_budget <= total_budget)
);
