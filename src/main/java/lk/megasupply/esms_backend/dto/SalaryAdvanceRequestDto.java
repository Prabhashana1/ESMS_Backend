package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SalaryAdvanceRequestDto {

    @NotNull(message = "Advance amount is required.")
    @DecimalMin(value = "1.00", message = "Advance amount must be greater than 0.")
    private BigDecimal amount;

    @Min(value = 2020, message = "Invalid deduction year.")
    @Max(value = 2100, message = "Invalid deduction year.")
    private int deductionYear;

    @Min(value = 1, message = "Deduction month must be between 1 and 12.")
    @Max(value = 12, message = "Deduction month must be between 1 and 12.")
    private int deductionMonth;

    @NotBlank(message = "Reason is required.")
    @Size(max = 255, message = "Reason cannot exceed 255 characters.")
    private String reason;
}