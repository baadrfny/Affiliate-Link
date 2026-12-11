package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Conversion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ConversionRepository extends JpaRepository<Conversion, Long> {

    Optional<Conversion> findByAdvertiserIdAndExternalConversionId(
            Long advertiserId, String externalConversionId);
}