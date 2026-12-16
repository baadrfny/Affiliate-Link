package com.affiliateLink.affiliate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommissionDecisionRequest(

        @NotBlank
        String decision,

        @Size(max = 500)
        String reason

) {
}