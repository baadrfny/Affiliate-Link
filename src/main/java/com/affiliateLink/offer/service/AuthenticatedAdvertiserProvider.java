package com.affiliateLink.offer.service;

import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the advertiser performing the request from Spring Security's
 * SecurityContext. The advertiser id is always derived from the authenticated
 * account email, never from client-supplied input.
 */
@Component
class AuthenticatedAdvertiserProvider {

    private static final String MISSING_AUTHENTICATION_MESSAGE =
            "Authenticated advertiser required";
    private static final String UNKNOWN_ADVERTISER_MESSAGE =
            "Authenticated advertiser not found";
    private static final String NOT_OWNER_MESSAGE =
            "You are not allowed to modify this resource";

    private final ProfileApi profileApi;

    AuthenticatedAdvertiserProvider(ProfileApi profileApi) {
        this.profileApi = profileApi;
    }

    Long currentAdvertiserId() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException(MISSING_AUTHENTICATION_MESSAGE);
        }

        return profileApi.findAdvertiserIdByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException(UNKNOWN_ADVERTISER_MESSAGE));
    }

    void checkOwnership(Long resourceAdvertiserId) {
        if (resourceAdvertiserId == null
                || !resourceAdvertiserId.equals(currentAdvertiserId())) {
            throw new AccessDeniedException(NOT_OWNER_MESSAGE);
        }
    }
}
