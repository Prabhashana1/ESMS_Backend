package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShopLocationDto {
    private Long id;
    private String shopName;
    private Double latitude;
    private Double longitude;
    private Double radiusMeters;
    private LocalDateTime updatedAt;
}