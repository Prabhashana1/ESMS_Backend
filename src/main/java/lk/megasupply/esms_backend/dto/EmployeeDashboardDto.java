package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmployeeDashboardDto {
    // Profile Info
    private String fullName;
    private String username;
    private String designation;
    private String employmentType;
    private boolean salaryStructureConfigured;

    // Today's Punch Status
    private String todayStatus;      // NOT_MARKED, ON_TIME, LATE, HALF_DAY, ON_LEAVE, ABSENT
    private String todayCheckIn;
    private String todayCheckOut;
    private Double todayWorkingHours;

    // Current Month Attendance Stats
    private int currentYear;
    private int currentMonth;
    private String currentMonthName;
    private int targetWorkingDays;
    private double presentDaysThisMonth;
    private double overtimeHoursThisMonth;

    // Leave Balances (Current Month Off-Days + Annual Quotas)
    private int monthlyFreeOffDays;
    private double remainingMonthlyOffDays;
    private int annualCasualQuota;
    private double remainingCasualDays;
    private int annualMedicalQuota;
    private double remainingMedicalDays;

    // Salary Advances (Current Month)
    private BigDecimal approvedAdvancesThisMonth;
    private BigDecimal remainingAdvanceLimit;
    private boolean currentMonthPayrollLocked;

    // Latest Released Payslip
    private Long latestPayslipId;
    private String latestPayslipPeriod;
    private BigDecimal latestNetSalary;
    private String latestPayslipStatus;

    // Recent Lists (Top 5)
    private List<LeaveRequestDto> myRecentLeaves;
    private List<SalaryAdvanceDto> myRecentAdvances;
}