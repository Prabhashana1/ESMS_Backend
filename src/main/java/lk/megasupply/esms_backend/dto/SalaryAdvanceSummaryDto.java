package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SalaryAdvanceSummaryDto {
    private Long userId;
    private String fullName;
    private int year;
    private int month;
    private String employmentType;
    private boolean salaryStructureConfigured;
    private boolean payrollLocked;   // True if payroll is already generated for this month
    private String payrollStatus;    // NONE, DRAFT, CONFIRMED, or PAID
    private BigDecimal maxMonthlyLimit;
    private BigDecimal approvedTotal;
    private BigDecimal pendingTotal;
    private BigDecimal remainingAvailable;
}