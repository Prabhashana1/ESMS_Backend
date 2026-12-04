package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class OwnerSalaryAdvanceCreateDto {

    @NotNull(message = "Employee is required.")
    private Long userId;

    @NotNull(message = "Advance amount is required.")
    @DecimalMin(value = "1.00", message = "Advance amount must be greater than 0.")
    private BigDecimal amount;

    private LocalDate advanceDate; // Optional: default today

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