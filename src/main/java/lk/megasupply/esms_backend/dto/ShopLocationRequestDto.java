package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class ShopLocationRequestDto {

    @NotBlank(message = "Shop name is required.")
    @Size(max = 100, message = "Shop name cannot exceed 100 characters.")
    private String shopName;

    @NotNull(message = "Latitude is required.")
    @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90.")
    @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90.")
    private Double latitude;

    @NotNull(message = "Longitude is required.")
    @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180.")
    @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180.")
    private Double longitude;

    @NotNull(message = "Allowed radius is required.")
    @DecimalMin(value = "10.0", message = "Allowed radius must be at least 10 meters.")
    @DecimalMax(value = "5000.0", message = "Allowed radius cannot exceed 5000 meters.")
    private Double radiusMeters;
}