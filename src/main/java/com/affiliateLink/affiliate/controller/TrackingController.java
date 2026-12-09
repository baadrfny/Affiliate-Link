package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.service.ClickTrackingService;
import com.affiliateLink.affiliate.service.ClickTrackingService.ClickResult;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/r")
public class TrackingController {

    private static final Logger log = LoggerFactory.getLogger(TrackingController.class);
    private static final String AFF_CLICK_ID = "aff_click_id";

    private final ClickTrackingService clickTrackingService;

    public TrackingController(ClickTrackingService clickTrackingService) {
        this.clickTrackingService = clickTrackingService;
    }

    @GetMapping("/{code}")
    public ResponseEntity<Void> redirect(@PathVariable String code,
                                         HttpServletRequest request) {

        ClickResult result = clickTrackingService.trackClick(code, request.getRemoteAddr());

        String location = result.destinationUrl()
                + "?" + AFF_CLICK_ID + "=" + result.clickId();

        log.debug("Redirecting tracking code {} to {}", code, location);

        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(location))
                .build();
    }
}
