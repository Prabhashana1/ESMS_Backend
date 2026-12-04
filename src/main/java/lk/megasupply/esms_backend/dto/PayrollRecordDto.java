package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayrollRecordDto {
    private Long id;
    private Long userId;
    private String fullName;
    private String username;
    private String designation;
    private String employmentType;

    private int payrollYear;
    private int payrollMonth;

    private int totalWorkingDays;
    private Double presentDays;
    private Double paidLeaveDays;
    private Double noPayDays;
    private Double totalOvertimeHours;

    private BigDecimal basicOrDailyEarnings;
    private BigDecimal overtimePay;
    private BigDecimal repairAllowance;
    private BigDecimal otherAllowances;
    private BigDecimal grossSalary;

    private BigDecimal noPayDeduction;
    private BigDecimal epfLiableSalary;
    private BigDecimal epfEmployee8;
    private BigDecimal salaryAdvanceDeduction;
    private BigDecimal totalDeductions;

    private BigDecimal epfEmployer12;
    private BigDecimal etfEmployer3;

    private BigDecimal netSalary;
    private String status;
    private LocalDateTime generatedAt;
}