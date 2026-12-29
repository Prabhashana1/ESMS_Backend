package lk.megasupply.esms_backend.service.impl;

import lk.megasupply.esms_backend.dto.ShopLocationDto;
import lk.megasupply.esms_backend.dto.ShopLocationRequestDto;
import lk.megasupply.esms_backend.entity.ShopLocation;
import lk.megasupply.esms_backend.repository.ShopLocationRepository;
import lk.megasupply.esms_backend.service.ShopLocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ShopLocationServiceImpl implements ShopLocationService {

    private final ShopLocationRepository shopLocationRepository;

    @Override
    @Transactional(readOnly = true)
    public ShopLocationDto getShopLocation() {
        ShopLocation location = shopLocationRepository.findFirstByOrderByIdAsc().orElse(null);
        return location != null ? mapToDto(location) : null;
    }

    @Override
    @Transactional
    public ShopLocationDto saveOrUpdateShopLocation(ShopLocationRequestDto dto) {
        ShopLocation location = shopLocationRepository.findFirstByOrderByIdAsc()
                .orElse(new ShopLocation());

        location.setShopName(dto.getShopName().trim());
        location.setLatitude(dto.getLatitude());
        location.setLongitude(dto.getLongitude());
        location.setRadiusMeters(dto.getRadiusMeters());

        ShopLocation saved = shopLocationRepository.save(location);
        return mapToDto(saved);
    }

    private ShopLocationDto mapToDto(ShopLocation loc) {
        return ShopLocationDto.builder()
                .id(loc.getId())
                .shopName(loc.getShopName())
                .latitude(loc.getLatitude())
                .longitude(loc.getLongitude())
                .radiusMeters(loc.getRadiusMeters())
                .updatedAt(loc.getUpdatedAt())
                .build();
    }
}