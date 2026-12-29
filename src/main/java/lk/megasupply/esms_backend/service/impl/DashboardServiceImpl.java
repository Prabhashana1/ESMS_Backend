package lk.megasupply.esms_backend.service.impl;

import lk.megasupply.esms_backend.dto.*;
import lk.megasupply.esms_backend.entity.*;
import lk.megasupply.esms_backend.enums.*;
import lk.megasupply.esms_backend.exception.ResourceNotFoundException;
import lk.megasupply.esms_backend.repository.*;
import lk.megasupply.esms_backend.service.DashboardService;
import lk.megasupply.esms_backend.service.LeaveRequestService;
import lk.megasupply.esms_backend.service.SalaryAdvanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final UserRepository userRepository;
    private final SalaryStructureRepository salaryStructureRepository;
    private final AttendanceRepository attendanceRepository;
    private final PayrollRecordRepository payrollRecordRepository;
    private final LeaveRequestService leaveRequestService;
    private final SalaryAdvanceService salaryAdvanceService;

    private static final int MONTHLY_OFF_DAYS = 5;

    @Override
    @Transactional(readOnly = true)
    public OwnerDashboardDto getOwnerDashboard() {
        LocalDate today = LocalDate.now();
        int year = today.getYear();
        int month = today.getMonthValue();
        String monthName = Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH);

        // 1. Staff & Salary Structure Counts
        List<User> allUsers = userRepository.findAll();
        int activeEmployees = 0;
        Set<Long> configuredUserIds = new HashSet<>();
        for (SalaryStructure ss : salaryStructureRepository.findAll()) {
            if (ss.getUser() != null) {
                configuredUserIds.add(ss.getUser().getId());
            }
        }

        int unconfiguredSalaryCount = 0;
        for (User u : allUsers) {
            if (u.isActive() && u.getRole() == Role.EMPLOYEE) {
                activeEmployees++;
                if (!configuredUserIds.contains(u.getId())) {
                    unconfiguredSalaryCount++;
                }
            }
        }

        // 2. Today's Attendance Breakdown (Active Employees Only)
        List<Attendance> todayRecords = attendanceRepository.findByDate(today);
        int onTime = 0, late = 0, halfDay = 0, onLeave = 0, markedPresentOrLeave = 0;
        for (Attendance a : todayRecords) {
            if (a.getUser() == null || !a.getUser().isActive() || a.getUser().getRole() != Role.EMPLOYEE) continue;
            if (a.getStatus() == AttendanceStatus.ON_TIME) {
                onTime++;
                markedPresentOrLeave++;
            } else if (a.getStatus() == AttendanceStatus.LATE) {
                late++;
                markedPresentOrLeave++;
            } else if (a.getStatus() == AttendanceStatus.HALF_DAY) {
                halfDay++;
                markedPresentOrLeave++;
            } else if (a.getStatus() == AttendanceStatus.ON_LEAVE || a.getStatus() == AttendanceStatus.HOLIDAY) {
                onLeave++;
                markedPresentOrLeave++;
            }
        }
        int absentOrNotMarked = Math.max(0, activeEmployees - markedPresentOrLeave);

        // 3. Leaves (Pending Count + Top 5 Recent)
        List<LeaveRequestDto> allLeaves = leaveRequestService.getAllLeaves("ALL");
        int pendingLeaves = 0;
        for (LeaveRequestDto lr : allLeaves) {
            if ("PENDING".equals(lr.getStatus())) {
                pendingLeaves++;
            }
        }
        List<LeaveRequestDto> recentLeaves = allLeaves.size() > 5 ? allLeaves.subList(0, 5) : allLeaves;

        // 4. Salary Advances (Pending Count/Total + Current Month Approved + Top 5 Recent)
        List<SalaryAdvanceDto> allAdvances = salaryAdvanceService.getAllAdvances("ALL");
        int pendingAdvanceCount = 0;
        BigDecimal pendingAdvanceAmount = BigDecimal.ZERO;
        BigDecimal approvedAdvancesMonth = BigDecimal.ZERO;

        for (SalaryAdvanceDto adv : allAdvances) {
            if ("PENDING".equals(adv.getStatus())) {
                pendingAdvanceCount++;
                pendingAdvanceAmount = pendingAdvanceAmount.add(adv.getAmount());
            } else if ("APPROVED".equals(adv.getStatus())
                    && adv.getDeductionYear() == year
                    && adv.getDeductionMonth() == month) {
                approvedAdvancesMonth = approvedAdvancesMonth.add(adv.getAmount());
            }
        }
        List<SalaryAdvanceDto> recentAdvances = allAdvances.size() > 5 ? allAdvances.subList(0, 5) : allAdvances;

        // 5. Current Month Payroll Totals
        List<PayrollRecord> monthPayrolls = payrollRecordRepository
                .findByPayrollYearAndPayrollMonthOrderByUserFullNameAsc(year, month);

        int draftCount = 0, confirmedCount = 0, paidCount = 0;
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;
        BigDecimal totalStatutory = BigDecimal.ZERO;

        for (PayrollRecord p : monthPayrolls) {
            if (p.getStatus() == PayrollStatus.DRAFT) draftCount++;
            else if (p.getStatus() == PayrollStatus.CONFIRMED) confirmedCount++;
            else if (p.getStatus() == PayrollStatus.PAID) paidCount++;

            totalGross = totalGross.add(p.getGrossSalary());
            totalNet = totalNet.add(p.getNetSalary());
            totalStatutory = totalStatutory.add(p.getEpfEmployer12()).add(p.getEtfEmployer3());
        }

        return OwnerDashboardDto.builder()
                .totalUsers(allUsers.size())
                .activeEmployees(activeEmployees)
                .unconfiguredSalaryCount(unconfiguredSalaryCount)
                .onTimeToday(onTime)
                .lateToday(late)
                .halfDayToday(halfDay)
                .onLeaveToday(onLeave)
                .absentOrNotMarkedToday(absentOrNotMarked)
                .pendingLeaveCount(pendingLeaves)
                .pendingAdvanceCount(pendingAdvanceCount)
                .pendingAdvanceAmount(pendingAdvanceAmount.setScale(2, RoundingMode.HALF_UP))
                .currentYear(year)
                .currentMonth(month)
                .currentMonthName(monthName)
                .payrollRecordsCount(monthPayrolls.size())
                .draftPayrollCount(draftCount)
                .confirmedPayrollCount(confirmedCount)
                .paidPayrollCount(paidCount)
                .totalGrossPayroll(totalGross.setScale(2, RoundingMode.HALF_UP))
                .totalNetPayroll(totalNet.setScale(2, RoundingMode.HALF_UP))
                .totalCompanyStatutory(totalStatutory.setScale(2, RoundingMode.HALF_UP))
                .totalApprovedAdvancesMonth(approvedAdvancesMonth.setScale(2, RoundingMode.HALF_UP))
                .recentLeaveRequests(new ArrayList<>(recentLeaves))
                .recentSalaryAdvances(new ArrayList<>(recentAdvances))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeDashboardDto getEmployeeDashboard(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        LocalDate today = LocalDate.now();
        int year = today.getYear();
        int month = today.getMonthValue();
        YearMonth ym = YearMonth.of(year, month);
        String monthName = Month.of(month).getDisplayName(TextStyle.FULL, Locale.ENGLISH);

        SalaryStructure structure = salaryStructureRepository.findByUserId(user.getId()).orElse(null);
        boolean configured = structure != null;
        String empType = configured ? structure.getEmploymentType().name() : "NOT_SET";

        // 1. Today's Punch Status
        Attendance todayAtt = attendanceRepository.findByUserUsernameAndDate(username, today).orElse(null);
        String todayStatus = (todayAtt != null && todayAtt.getStatus() != null) ? todayAtt.getStatus().name() : "NOT_MARKED";
        String todayIn = (todayAtt != null && todayAtt.getCheckInTime() != null) ? todayAtt.getCheckInTime().toString() : null;
        String todayOut = (todayAtt != null && todayAtt.getCheckOutTime() != null) ? todayAtt.getCheckOutTime().toString() : null;
        Double todayHrs = (todayAtt != null && todayAtt.getWorkingHours() != null) ? todayAtt.getWorkingHours() : 0.0;

        // 2. Current Month Attendance Stats
        List<Attendance> monthAtt = attendanceRepository
                .findByUserIdAndDateBetweenOrderByDateDesc(user.getId(), ym.atDay(1), ym.atEndOfMonth());

        double presentDays = 0.0;
        double otHours = 0.0;
        for (Attendance a : monthAtt) {
            if (a.getStatus() == AttendanceStatus.ON_TIME || a.getStatus() == AttendanceStatus.LATE) {
                presentDays += 1.0;
            } else if (a.getStatus() == AttendanceStatus.HALF_DAY) {
                presentDays += 0.5;
            }
            if (a.getOvertimeHours() != null && a.getOvertimeHours() > 0) {
                otHours += a.getOvertimeHours();
            }
        }
        otHours = Math.round(otHours * 100.0) / 100.0;
        int targetWorkingDays = (configured && structure.getEmploymentType() == EmploymentType.PERMANENT)
                ? (ym.lengthOfMonth() - MONTHLY_OFF_DAYS)
                : ym.lengthOfMonth();

        // 3. Leave Balances & Recent Leaves
        LeaveBalanceDto leaveBalance = leaveRequestService.getMyLeaveBalance(username, year, month);
        List<LeaveRequestDto> myLeaves = leaveRequestService.getMyLeaves(username);
        List<LeaveRequestDto> recentLeaves = myLeaves.size() > 5 ? myLeaves.subList(0, 5) : myLeaves;

        // 4. Advance Summary & Recent Advances
        SalaryAdvanceSummaryDto advSummary = salaryAdvanceService.getMyAdvanceSummary(username, year, month);
        List<SalaryAdvanceDto> myAdvances = salaryAdvanceService.getMyAdvances(username);
        List<SalaryAdvanceDto> recentAdvances = myAdvances.size() > 5 ? myAdvances.subList(0, 5) : myAdvances;

        // 5. Latest Released Payslip
        List<PayrollRecord> releasedPayslips = payrollRecordRepository
                .findByUserUsernameAndStatusInOrderByPayrollYearDescPayrollMonthDesc(
                        username, List.of(PayrollStatus.CONFIRMED, PayrollStatus.PAID)
                );

        Long latestPayslipId = null;
        String latestPeriod = null;
        BigDecimal latestNet = null;
        String latestStatus = null;
        if (!releasedPayslips.isEmpty()) {
            PayrollRecord latest = releasedPayslips.get(0);
            latestPayslipId = latest.getId();
            latestPeriod = Month.of(latest.getPayrollMonth()).getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + latest.getPayrollYear();
            latestNet = latest.getNetSalary();
            latestStatus = latest.getStatus().name();
        }

        return EmployeeDashboardDto.builder()
                .fullName(user.getFullName())
                .username(user.getUsername())
                .designation(user.getDesignation() != null ? user.getDesignation().name() : "")
                .employmentType(empType)
                .salaryStructureConfigured(configured)
                .todayStatus(todayStatus)
                .todayCheckIn(todayIn)
                .todayCheckOut(todayOut)
                .todayWorkingHours(todayHrs)
                .currentYear(year)
                .currentMonth(month)
                .currentMonthName(monthName)
                .targetWorkingDays(targetWorkingDays)
                .presentDaysThisMonth(presentDays)
                .overtimeHoursThisMonth(otHours)
                .monthlyFreeOffDays(leaveBalance.getMonthlyFreeOffDays())
                .remainingMonthlyOffDays(leaveBalance.getRemainingMonthlyOffDays())
                .annualCasualQuota(leaveBalance.getAnnualCasualQuota())
                .remainingCasualDays(leaveBalance.getRemainingCasualDays())
                .annualMedicalQuota(leaveBalance.getAnnualMedicalQuota())
                .remainingMedicalDays(leaveBalance.getRemainingMedicalDays())
                .approvedAdvancesThisMonth(advSummary.getApprovedTotal())
                .remainingAdvanceLimit(advSummary.getRemainingAvailable())
                .currentMonthPayrollLocked(advSummary.isPayrollLocked())
                .latestPayslipId(latestPayslipId)
                .latestPayslipPeriod(latestPeriod)
                .latestNetSalary(latestNet)
                .latestPayslipStatus(latestStatus)
                .myRecentLeaves(new ArrayList<>(recentLeaves))
                .myRecentAdvances(new ArrayList<>(recentAdvances))
                .build();
    }
}