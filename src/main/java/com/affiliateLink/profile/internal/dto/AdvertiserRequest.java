package com.affiliateLink.profile.internal.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdvertiserRequest(

        @NotBlank(message = "Company name cannot be blank")
        @Size(max = 255)
        String companyName,

        @NotBlank(message = "Sector cannot be blank")
        @Size(max = 100)
        String sector,

        @NotBlank(message = "Email cannot be blank")
        @Email(message = "Invalid email format")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must contain at least 8 characters")
        String password,

        String website

) {}