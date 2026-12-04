package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PayrollStatusUpdateDto {

    @NotBlank(message = "Status is required (CONFIRMED or PAID).")
    private String status;
}