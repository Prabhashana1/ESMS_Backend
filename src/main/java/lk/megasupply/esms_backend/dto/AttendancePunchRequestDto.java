package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AttendancePunchRequestDto {

    @NotNull(message = "GPS latitude is required. Please enable location access in your browser.")
    @DecimalMin(value = "-90.0", message = "Invalid latitude.")
    @DecimalMax(value = "90.0", message = "Invalid latitude.")
    private Double latitude;

    @NotNull(message = "GPS longitude is required. Please enable location access in your browser.")
    @DecimalMin(value = "-180.0", message = "Invalid longitude.")
    @DecimalMax(value = "180.0", message = "Invalid longitude.")
    private Double longitude;
}