package lk.megasupply.esms_backend.controller;

import jakarta.validation.Valid;
import lk.megasupply.esms_backend.dto.ShopLocationDto;
import lk.megasupply.esms_backend.dto.ShopLocationRequestDto;
import lk.megasupply.esms_backend.service.ShopLocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shop-location")
@RequiredArgsConstructor
public class ShopLocationController {

    private final ShopLocationService shopLocationService;

    // Allow both Owner and Employee to view the shop geo-fence location
    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<ShopLocationDto> getShopLocation() {
        ShopLocationDto dto = shopLocationService.getShopLocation();
        if (dto == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(dto);
    }

    // OWNER ONLY: Set or update the shop location and allowed radius
    @PutMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<ShopLocationDto> saveOrUpdateShopLocation(
            @Valid @RequestBody ShopLocationRequestDto dto) {
        return ResponseEntity.ok(shopLocationService.saveOrUpdateShopLocation(dto));
    }
}