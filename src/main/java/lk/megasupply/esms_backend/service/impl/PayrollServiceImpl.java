package lk.megasupply.esms_backend.service.impl;

import lk.megasupply.esms_backend.dto.PayrollAllowanceUpdateDto;
import lk.megasupply.esms_backend.dto.PayrollRecordDto;
import lk.megasupply.esms_backend.dto.PayrollStatusUpdateDto;
import lk.megasupply.esms_backend.entity.*;
import lk.megasupply.esms_backend.enums.*;
import lk.megasupply.esms_backend.exception.BadRequestException;
import lk.megasupply.esms_backend.exception.ResourceNotFoundException;
import lk.megasupply.esms_backend.repository.*;
import lk.megasupply.esms_backend.service.PayrollService;
import lk.megasupply.esms_backend.service.PayslipReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PayrollServiceImpl implements PayrollService {

    private final PayrollRecordRepository payrollRecordRepository;
    private final SalaryStructureRepository salaryStructureRepository;
    private final AttendanceRepository attendanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final SalaryAdvanceRepository salaryAdvanceRepository;
    private final PayslipReportService payslipReportService;

    // Mega Supply Policy: Permanent staff get 5 paid off-days per month
    private static final int MONTHLY_OFF_DAYS = 5;

    // Sri Lankan Statutory EPF / ETF Rates
    private static final BigDecimal EPF_EMPLOYEE_RATE = new BigDecimal("0.08");
    private static final BigDecimal EPF_EMPLOYER_RATE = new BigDecimal("0.12");
    private static final BigDecimal ETF_EMPLOYER_RATE = new BigDecimal("0.03");

    @Override
    @Transactional
    public List<PayrollRecordDto> generateMonthlyPayroll(int year, int month) {

        if (YearMonth.of(year, month).isAfter(YearMonth.now())) {
            throw new BadRequestException("Cannot generate payroll for a future month.");
        }

        List<SalaryStructure> structures = salaryStructureRepository.findAll();
        List<SalaryStructure> activeStructures = new ArrayList<>();
        for (SalaryStructure s : structures) {
            if (s.getUser() != null && s.getUser().isActive()) {
                activeStructures.add(s);
            }
        }

        if (activeStructures.isEmpty()) {
            throw new BadRequestException("No active employees with configured salary structures found.");
        }

        YearMonth ym = YearMonth.of(year, month);
        int daysInMonth = ym.lengthOfMonth();
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        for (SalaryStructure structure : activeStructures) {
            User user = structure.getUser();
            PayrollRecord existing = payrollRecordRepository
                    .findByUserIdAndPayrollYearAndPayrollMonth(user.getId(), year, month)
                    .orElse(null);

            // Do not overwrite CONFIRMED or PAID payroll records (audit safety)
            if (existing != null && existing.getStatus() != PayrollStatus.DRAFT) {
                continue;
            }

            PayrollRecord record = (existing != null) ? existing : new PayrollRecord();
            record.setUser(user);
            record.setPayrollYear(year);
            record.setPayrollMonth(month);
            record.setStatus(PayrollStatus.DRAFT);

            // Preserve any allowances already entered on a DRAFT record
            BigDecimal repairAllowance = record.getRepairAllowance() != null ? record.getRepairAllowance() : BigDecimal.ZERO;
            BigDecimal otherAllowances = record.getOtherAllowances() != null ? record.getOtherAllowances() : BigDecimal.ZERO;
            record.setRepairAllowance(repairAllowance);
            record.setOtherAllowances(otherAllowances);

            // 1. Attendance & Overtime Calculation
            List<Attendance> attendances = attendanceRepository
                    .findByUserIdAndDateBetweenOrderByDateDesc(user.getId(), monthStart, monthEnd);

            LocalDate today = LocalDate.now();
            double presentDays = 0.0;
            double holidayDays = 0.0;
            double totalOtHours = 0.0;
            for (Attendance a : attendances) {
                // Block payroll if a past attendance record has check-in without check-out
                if (a.getCheckInTime() != null && a.getCheckOutTime() == null && a.getDate().isBefore(today)) {
                    throw new BadRequestException(
                            user.getFullName() + " has a missing check-out on " + a.getDate() +
                                    ". Please edit the attendance record before generating payroll."
                    );
                }

                if (a.getStatus() == AttendanceStatus.ON_TIME || a.getStatus() == AttendanceStatus.LATE) {
                    presentDays += 1.0;
                } else if (a.getStatus() == AttendanceStatus.HALF_DAY) {
                    presentDays += 0.5;
                } else if (a.getStatus() == AttendanceStatus.HOLIDAY) {
                    holidayDays += 1.0;
                }
                if (a.getOvertimeHours() != null && a.getOvertimeHours() > 0) {
                    totalOtHours += a.getOvertimeHours();
                }
            }
            totalOtHours = Math.round(totalOtHours * 100.0) / 100.0;

            // 2. Approved Paid Leaves (CASUAL & MEDICAL only — MONTHLY_OFF is already handled via daysInMonth - 5)
            List<LeaveRequest> approvedLeaves = leaveRequestRepository
                    .findApprovedLeavesInMonth(user.getId(), RequestStatus.APPROVED, monthStart, monthEnd);

            double paidLeaveDays = 0.0;
            for (LeaveRequest lr : approvedLeaves) {
                if (lr.getLeaveType() == LeaveType.CASUAL || lr.getLeaveType() == LeaveType.MEDICAL) {
                    if (lr.getTotalDays() != null && lr.getTotalDays() == 0.5) {
                        paidLeaveDays += 0.5;
                    } else {
                        LocalDate overlapStart = lr.getStartDate().isBefore(monthStart) ? monthStart : lr.getStartDate();
                        LocalDate overlapEnd = lr.getEndDate().isAfter(monthEnd) ? monthEnd : lr.getEndDate();
                        if (!overlapEnd.isBefore(overlapStart)) {
                            paidLeaveDays += (ChronoUnit.DAYS.between(overlapStart, overlapEnd) + 1);
                        }
                    }
                }
            }

            // 3. Approved Salary Advances for this deduction month
            List<SalaryAdvance> approvedAdvances = salaryAdvanceRepository
                    .findByUserIdAndDeductionYearAndDeductionMonthAndStatus(user.getId(), year, month, RequestStatus.APPROVED);

            BigDecimal advanceDeduction = BigDecimal.ZERO;
            for (SalaryAdvance adv : approvedAdvances) {
                advanceDeduction = advanceDeduction.add(adv.getAmount());
            }
            advanceDeduction = advanceDeduction.setScale(2, RoundingMode.HALF_UP);

            // 4. Earnings, No-Pay & EPF/ETF Calculation
            BigDecimal otRate = structure.getHourlyOvertimeRate() != null ? structure.getHourlyOvertimeRate() : BigDecimal.ZERO;
            BigDecimal overtimePay = BigDecimal.valueOf(totalOtHours).multiply(otRate).setScale(2, RoundingMode.HALF_UP);

            int totalWorkingDays;
            double noPayDays;
            BigDecimal basicOrDailyEarnings;
            BigDecimal noPayDeduction;

            if (structure.getEmploymentType() == EmploymentType.PERMANENT) {
                totalWorkingDays = daysInMonth - MONTHLY_OFF_DAYS;
                basicOrDailyEarnings = structure.getBasicSalary().setScale(2, RoundingMode.HALF_UP);
                // Count paid shop holidays (HOLIDAY) under paidLeaveDays for permanent employees
                paidLeaveDays += holidayDays;
                double coveredDays = presentDays + paidLeaveDays;
                noPayDays = Math.max(0.0, totalWorkingDays - coveredDays);
                BigDecimal perDayRate = basicOrDailyEarnings.divide(BigDecimal.valueOf(totalWorkingDays), 6, RoundingMode.HALF_UP);
                noPayDeduction = perDayRate.multiply(BigDecimal.valueOf(noPayDays)).setScale(2, RoundingMode.HALF_UP);
            } else {
                // DAILY_WAGE
                totalWorkingDays = daysInMonth;
                noPayDays = 0.0;
                noPayDeduction = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                BigDecimal dailyRate = structure.getDailyRate() != null ? structure.getDailyRate() : BigDecimal.ZERO;
                basicOrDailyEarnings = dailyRate.multiply(BigDecimal.valueOf(presentDays)).setScale(2, RoundingMode.HALF_UP);
            }

            // EPF & ETF Statutory Calculation
            BigDecimal epfLiableSalary = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal epfEmployee8 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal epfEmployer12 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal etfEmployer3 = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            if (structure.isEpfEtfEligible()) {
                epfLiableSalary = basicOrDailyEarnings.subtract(noPayDeduction);
                if (epfLiableSalary.compareTo(BigDecimal.ZERO) < 0) {
                    epfLiableSalary = BigDecimal.ZERO;
                }
                epfLiableSalary = epfLiableSalary.setScale(2, RoundingMode.HALF_UP);
                epfEmployee8 = epfLiableSalary.multiply(EPF_EMPLOYEE_RATE).setScale(2, RoundingMode.HALF_UP);
                epfEmployer12 = epfLiableSalary.multiply(EPF_EMPLOYER_RATE).setScale(2, RoundingMode.HALF_UP);
                etfEmployer3 = epfLiableSalary.multiply(ETF_EMPLOYER_RATE).setScale(2, RoundingMode.HALF_UP);
            }

            // Gross & Net Salary
            BigDecimal grossSalary = basicOrDailyEarnings
                    .add(overtimePay)
                    .add(repairAllowance)
                    .add(otherAllowances)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal totalDeductions = noPayDeduction
                    .add(epfEmployee8)
                    .add(advanceDeduction);

            BigDecimal netSalary = grossSalary.subtract(totalDeductions).setScale(2, RoundingMode.HALF_UP);

            // Populate Entity
            record.setTotalWorkingDays(totalWorkingDays);
            record.setPresentDays(presentDays);
            record.setPaidLeaveDays(paidLeaveDays);
            record.setNoPayDays(noPayDays);
            record.setTotalOvertimeHours(totalOtHours);
            record.setBasicOrDailyEarnings(basicOrDailyEarnings);
            record.setOvertimePay(overtimePay);
            record.setGrossSalary(grossSalary);
            record.setNoPayDeduction(noPayDeduction);
            record.setEpfLiableSalary(epfLiableSalary);
            record.setEpfEmployee8(epfEmployee8);
            record.setSalaryAdvanceDeduction(advanceDeduction);
            record.setEpfEmployer12(epfEmployer12);
            record.setEtfEmployer3(etfEmployer3);
            record.setNetSalary(netSalary);

            payrollRecordRepository.save(record);
        }

        return getMonthlyPayroll(year, month, "ALL");
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayrollRecordDto> getMonthlyPayroll(int year, int month, String status) {
        List<PayrollRecord> records;

        if (status != null && !status.trim().isEmpty() && !status.equalsIgnoreCase("ALL")) {
            PayrollStatus payrollStatus;
            try {
                payrollStatus = PayrollStatus.valueOf(status.trim().toUpperCase());
            } catch (Exception e) {
                throw new BadRequestException("Invalid status filter. Use DRAFT, CONFIRMED, or PAID.");
            }
            records = payrollRecordRepository.findByPayrollYearAndPayrollMonthAndStatusOrderByUserFullNameAsc(year, month, payrollStatus);
        } else {
            records = payrollRecordRepository.findByPayrollYearAndPayrollMonthOrderByUserFullNameAsc(year, month);
        }

        return mapListToDto(records);
    }

    @Override
    @Transactional
    public PayrollRecordDto updateAllowances(Long id, PayrollAllowanceUpdateDto dto) {
        PayrollRecord record = payrollRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll record not found with id: " + id));

        if (record.getStatus() != PayrollStatus.DRAFT) {
            throw new BadRequestException("Allowances can only be edited while payroll status is DRAFT.");
        }

        BigDecimal repair = dto.getRepairAllowance().setScale(2, RoundingMode.HALF_UP);
        BigDecimal other = dto.getOtherAllowances().setScale(2, RoundingMode.HALF_UP);

        record.setRepairAllowance(repair);
        record.setOtherAllowances(other);

        // Recalculate Gross & Net Salary
        BigDecimal gross = record.getBasicOrDailyEarnings()
                .add(record.getOvertimePay())
                .add(repair)
                .add(other)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalDeductions = record.getNoPayDeduction()
                .add(record.getEpfEmployee8())
                .add(record.getSalaryAdvanceDeduction());

        BigDecimal net = gross.subtract(totalDeductions).setScale(2, RoundingMode.HALF_UP);

        record.setGrossSalary(gross);
        record.setNetSalary(net);

        PayrollRecord saved = payrollRecordRepository.save(record);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    public PayrollRecordDto updateStatus(Long id, PayrollStatusUpdateDto dto) {
        PayrollRecord record = payrollRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll record not found with id: " + id));

        PayrollStatus newStatus;
        try {
            newStatus = PayrollStatus.valueOf(dto.getStatus().trim().toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Invalid payroll status. Use CONFIRMED or PAID.");
        }

        if (record.getStatus() == PayrollStatus.PAID) {
            throw new BadRequestException("This payroll record is already marked as PAID.");
        }
        if (record.getStatus() == PayrollStatus.DRAFT && newStatus != PayrollStatus.CONFIRMED) {
            throw new BadRequestException("A DRAFT payroll must be CONFIRMED before marking it as PAID.");
        }
        if (record.getStatus() == PayrollStatus.CONFIRMED && newStatus != PayrollStatus.PAID) {
            throw new BadRequestException("A CONFIRMED payroll can only transition to PAID.");
        }

        record.setStatus(newStatus);
        PayrollRecord saved = payrollRecordRepository.save(record);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    public List<PayrollRecordDto> confirmAllDrafts(int year, int month) {
        List<PayrollRecord> drafts = payrollRecordRepository
                .findByPayrollYearAndPayrollMonthAndStatusOrderByUserFullNameAsc(year, month, PayrollStatus.DRAFT);

        if (drafts.isEmpty()) {
            throw new BadRequestException("No DRAFT payroll records found to confirm for this month.");
        }

        for (PayrollRecord record : drafts) {
            record.setStatus(PayrollStatus.CONFIRMED);
            payrollRecordRepository.save(record);
        }

        return getMonthlyPayroll(year, month, "ALL");
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayrollRecordDto> getMyPayslips(String username, Integer year, Integer month) {
        List<PayrollRecord> records = payrollRecordRepository
                .findByUserUsernameAndStatusInOrderByPayrollYearDescPayrollMonthDesc(
                        username, List.of(PayrollStatus.CONFIRMED, PayrollStatus.PAID)
                );

        List<PayrollRecordDto> result = new ArrayList<>();
        for (PayrollRecord r : records) {
            if (year != null && r.getPayrollYear() != year) continue;
            if (month != null && month > 0 && r.getPayrollMonth() != month) continue;
            result.add(mapToDto(r));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] getPayslipPdf(Long payrollId, String requestingUsername, boolean isOwner) {
        PayrollRecord record = payrollRecordRepository.findById(payrollId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll record not found with id: " + payrollId));

        if (!isOwner) {
            if (!record.getUser().getUsername().equals(requestingUsername)) {
                throw new AccessDeniedException("You do not have permission to access another employee's payslip.");
            }
            if (record.getStatus() == PayrollStatus.DRAFT) {
                throw new BadRequestException("This payslip is still in DRAFT status and not yet released.");
            }
        }

        SalaryStructure structure = salaryStructureRepository.findByUserId(record.getUser().getId()).orElse(null);
        return payslipReportService.generatePayslipPdf(record, structure);
    }

    private List<PayrollRecordDto> mapListToDto(List<PayrollRecord> records) {
        List<PayrollRecordDto> list = new ArrayList<>();
        for (PayrollRecord r : records) {
            list.add(mapToDto(r));
        }
        return list;
    }

    private PayrollRecordDto mapToDto(PayrollRecord r) {
        SalaryStructure structure = salaryStructureRepository.findByUserId(r.getUser().getId()).orElse(null);

        BigDecimal totalDeductions = r.getNoPayDeduction()
                .add(r.getEpfEmployee8())
                .add(r.getSalaryAdvanceDeduction())
                .setScale(2, RoundingMode.HALF_UP);

        return PayrollRecordDto.builder()
                .id(r.getId())
                .userId(r.getUser().getId())
                .fullName(r.getUser().getFullName())
                .username(r.getUser().getUsername())
                .designation(r.getUser().getDesignation() != null ? r.getUser().getDesignation().name() : "")
                .employmentType(structure != null ? structure.getEmploymentType().name() : "")
                .payrollYear(r.getPayrollYear())
                .payrollMonth(r.getPayrollMonth())
                .totalWorkingDays(r.getTotalWorkingDays())
                .presentDays(r.getPresentDays())
                .paidLeaveDays(r.getPaidLeaveDays())
                .noPayDays(r.getNoPayDays())
                .totalOvertimeHours(r.getTotalOvertimeHours())
                .basicOrDailyEarnings(r.getBasicOrDailyEarnings())
                .overtimePay(r.getOvertimePay())
                .repairAllowance(r.getRepairAllowance())
                .otherAllowances(r.getOtherAllowances())
                .grossSalary(r.getGrossSalary())
                .noPayDeduction(r.getNoPayDeduction())
                .epfLiableSalary(r.getEpfLiableSalary())
                .epfEmployee8(r.getEpfEmployee8())
                .salaryAdvanceDeduction(r.getSalaryAdvanceDeduction())
                .totalDeductions(totalDeductions)
                .epfEmployer12(r.getEpfEmployer12())
                .etfEmployer3(r.getEtfEmployer3())
                .netSalary(r.getNetSalary())
                .status(r.getStatus() != null ? r.getStatus().name() : "")
                .generatedAt(r.getGeneratedAt())
                .build();
    }
}