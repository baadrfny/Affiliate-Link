package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.dto.PostbackResponse;
import com.affiliateLink.affiliate.dto.PostbackResult;
import com.affiliateLink.affiliate.service.ConversionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/postbacks")
public class PostbackController {

    private final ConversionService conversionService;

    public PostbackController(ConversionService conversionService) {
        this.conversionService = conversionService;
    }

    @PostMapping
    public ResponseEntity<PostbackResponse> declare(@Valid @RequestBody PostbackRequest request) {
        PostbackResult result = conversionService.declare(request);
        return ResponseEntity
                .status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.response());
    }
}