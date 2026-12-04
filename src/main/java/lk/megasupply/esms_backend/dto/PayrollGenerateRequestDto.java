package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class PayrollGenerateRequestDto {

    @Min(value = 2020, message = "Invalid payroll year.")
    @Max(value = 2100, message = "Invalid payroll year.")
    private int year;

    @Min(value = 1, message = "Payroll month must be between 1 and 12.")
    @Max(value = 12, message = "Payroll month must be between 1 and 12.")
    private int month;
}