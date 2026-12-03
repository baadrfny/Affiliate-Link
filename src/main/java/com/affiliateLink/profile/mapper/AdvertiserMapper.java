package com.affiliateLink.profile.mapper;

import com.affiliateLink.profile.internal.dto.AdvertiserRequest;
import com.affiliateLink.profile.internal.dto.AdvertiserResponse;
import com.affiliateLink.profile.internal.entity.Advertiser;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface AdvertiserMapper {

    @Mapping(target = "statu", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "role", ignore = true)
    Advertiser toEntity(AdvertiserRequest request);

    AdvertiserResponse toResponse(Advertiser advertiser);

    List<AdvertiserResponse> toResponses(List<Advertiser> advertisers);
}
