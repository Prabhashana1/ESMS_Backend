package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PayrollAllowanceUpdateDto {

    @NotNull(message = "Repair allowance is required.")
    @DecimalMin(value = "0.00", message = "Repair allowance cannot be negative.")
    private BigDecimal repairAllowance;

    @NotNull(message = "Other allowances is required.")
    @DecimalMin(value = "0.00", message = "Other allowances cannot be negative.")
    private BigDecimal otherAllowances;
}