package com.affiliateLink.affiliate.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Runs after authentication and before the controller:
 * counts each postback per advertiser (identified by the token).
 */
@Component
public class PostbackRateLimitInterceptor implements HandlerInterceptor {

    private final PostbackRateLimiter rateLimiter;

    public PostbackRateLimitInterceptor(PostbackRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        // Only advertisers are limited; other roles get their normal 403.
        if (isAdvertiser(authentication)) {
            rateLimiter.check(authentication.getName());
        }
        return true;
    }

    private boolean isAdvertiser(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADVERTISER".equals(a.getAuthority()));
    }
}
