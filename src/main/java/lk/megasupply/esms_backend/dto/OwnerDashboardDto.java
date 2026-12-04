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
public class OwnerDashboardDto {
    // Staff Overview
    private int totalUsers;
    private int activeEmployees;
    private int unconfiguredSalaryCount;

    // Today's Attendance Overview
    private int onTimeToday;
    private int lateToday;
    private int halfDayToday;
    private int onLeaveToday;
    private int absentOrNotMarkedToday;

    // Pending Approvals
    private int pendingLeaveCount;
    private int pendingAdvanceCount;
    private BigDecimal pendingAdvanceAmount;

    // Current Month Payroll Overview
    private int currentYear;
    private int currentMonth;
    private String currentMonthName;
    private int payrollRecordsCount;
    private int draftPayrollCount;
    private int confirmedPayrollCount;
    private int paidPayrollCount;
    private BigDecimal totalGrossPayroll;
    private BigDecimal totalNetPayroll;
    private BigDecimal totalCompanyStatutory;
    private BigDecimal totalApprovedAdvancesMonth;

    // Recent Lists (Top 5)
    private List<LeaveRequestDto> recentLeaveRequests;
    private List<SalaryAdvanceDto> recentSalaryAdvances;
}