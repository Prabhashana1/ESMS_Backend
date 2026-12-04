package lk.megasupply.esms_backend.service.impl;

import lk.megasupply.esms_backend.dto.LeaveBalanceDto;
import lk.megasupply.esms_backend.dto.LeaveRequestCreateDto;
import lk.megasupply.esms_backend.dto.LeaveRequestDto;
import lk.megasupply.esms_backend.dto.LeaveReviewDto;
import lk.megasupply.esms_backend.entity.*;
import lk.megasupply.esms_backend.enums.*;
import lk.megasupply.esms_backend.exception.BadRequestException;
import lk.megasupply.esms_backend.exception.ResourceNotFoundException;
import lk.megasupply.esms_backend.repository.*;
import lk.megasupply.esms_backend.service.LeaveRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LeaveRequestServiceImpl implements LeaveRequestService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final UserRepository userRepository;
    private final SalaryStructureRepository salaryStructureRepository;
    private final AttendanceRepository attendanceRepository;
    private final PayrollRecordRepository payrollRecordRepository;

    // Mega Supply Policy: Permanent සේවකයින්ට මාසිකව වැටුප් සහිත නිවාඩු 5ක් හිමිය
    private static final int MONTHLY_FREE_OFF_DAYS = 5;

    @Override
    @Transactional
    public LeaveRequestDto applyLeave(String username, LeaveRequestCreateDto dto) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        // 1. Validate Leave Type
        LeaveType leaveType;
        try {
            leaveType = LeaveType.valueOf(dto.getLeaveType().trim().toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Invalid leave type. Use MONTHLY_OFF, CASUAL, MEDICAL, or NO_PAY.");
        }

        LocalDate startDate = dto.getStartDate();
        LocalDate endDate = dto.getEndDate();

        // 2. Date Validations
        if (endDate.isBefore(startDate)) {
            throw new BadRequestException("End date cannot be earlier than start date.");
        }
        if (startDate.getYear() != endDate.getYear()) {
            throw new BadRequestException("Leave request cannot span across two different years. Please submit separate requests.");
        }
        if (leaveType == LeaveType.MONTHLY_OFF && startDate.getMonthValue() != endDate.getMonthValue()) {
            throw new BadRequestException("Monthly Off-Day requests cannot span across two different months. Please submit separate requests.");
        }

        // 3. Calculate Total Days on Backend (supports Full Day & Half Day)
        double totalDays;
        if (dto.isHalfDay()) {
            if (!startDate.equals(endDate)) {
                throw new BadRequestException("Half-day leave can only be applied for a single date.");
            }
            totalDays = 0.5;
        } else {
            totalDays = (double) (ChronoUnit.DAYS.between(startDate, endDate) + 1);
        }

        // 4. Check Overlapping Leave Requests (PENDING or APPROVED)
        boolean hasOverlap = leaveRequestRepository.existsOverlappingLeave(
                user.getId(),
                startDate,
                endDate,
                List.of(RequestStatus.PENDING, RequestStatus.APPROVED)
        );
        if (hasOverlap) {
            throw new BadRequestException("You already have a pending or approved leave request overlapping these dates.");
        }

        // 5. Check Leave Quota Balance for MONTHLY_OFF, CASUAL & MEDICAL
        if (leaveType != LeaveType.NO_PAY) {
            LeaveBalanceDto balance = buildLeaveBalance(user, startDate.getYear(), startDate.getMonthValue());

            if (!balance.isSalaryStructureConfigured()) {
                throw new BadRequestException("Your salary structure has not been configured yet. Contact the Owner or apply for NO_PAY leave.");
            }

            if (leaveType == LeaveType.MONTHLY_OFF) {
                if (balance.getMonthlyFreeOffDays() <= 0) {
                    throw new BadRequestException("Monthly Paid Off-Days are only available for Permanent employees.");
                }
                double available = balance.getMonthlyFreeOffDays() - balance.getUsedMonthlyOffDays() - balance.getPendingMonthlyOffDays();
                if (totalDays > available) {
                    throw new BadRequestException("Insufficient Monthly Off-Days balance for this month. Available (excluding pending): " + Math.max(0.0, available) + " day(s).");
                }
            } else if (leaveType == LeaveType.CASUAL) {
                double available = balance.getAnnualCasualQuota() - balance.getUsedCasualDays() - balance.getPendingCasualDays();
                if (totalDays > available) {
                    throw new BadRequestException("Insufficient Casual Leave balance. Available (excluding pending): " + Math.max(0.0, available) + " day(s).");
                }
            } else if (leaveType == LeaveType.MEDICAL) {
                double available = balance.getAnnualMedicalQuota() - balance.getUsedMedicalDays() - balance.getPendingMedicalDays();
                if (totalDays > available) {
                    throw new BadRequestException("Insufficient Medical Leave balance. Available (excluding pending): " + Math.max(0.0, available) + " day(s).");
                }
            }
        }

        // 6. Save Leave Request
        LeaveRequest leaveRequest = LeaveRequest.builder()
                .user(user)
                .leaveType(leaveType)
                .startDate(startDate)
                .endDate(endDate)
                .totalDays(totalDays)
                .reason(dto.getReason().trim())
                .status(RequestStatus.PENDING)
                .build();

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        return mapToDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveRequestDto> getMyLeaves(String username) {
        List<LeaveRequest> list = leaveRequestRepository.findByUserUsernameOrderByRequestedAtDesc(username);
        return mapListToDto(list);
    }

    @Override
    @Transactional(readOnly = true)
    public LeaveBalanceDto getMyLeaveBalance(String username, int year, int month) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
        return buildLeaveBalance(user, year, month);
    }

    @Override
    @Transactional
    public void cancelMyLeave(String username, Long leaveId) {
        LeaveRequest leave = leaveRequestRepository.findById(leaveId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found with id: " + leaveId));

        if (!leave.getUser().getUsername().equals(username)) {
            throw new BadRequestException("You can only cancel your own leave requests.");
        }

        if (leave.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING leave requests can be cancelled.");
        }

        leaveRequestRepository.delete(leave);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveRequestDto> getAllLeaves(String status) {
        List<LeaveRequest> list;

        if (status != null && !status.trim().isEmpty() && !status.equalsIgnoreCase("ALL")) {
            RequestStatus requestStatus;
            try {
                requestStatus = RequestStatus.valueOf(status.trim().toUpperCase());
            } catch (Exception e) {
                throw new BadRequestException("Invalid status filter. Use PENDING, APPROVED, or REJECTED.");
            }
            list = leaveRequestRepository.findByStatusOrderByRequestedAtDesc(requestStatus);
        } else {
            list = leaveRequestRepository.findAllByOrderByRequestedAtDesc();
        }

        return mapListToDto(list);
    }

    @Override
    @Transactional(readOnly = true)
    public LeaveBalanceDto getUserLeaveBalance(Long userId, int year, int month) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return buildLeaveBalance(user, year, month);
    }

    @Override
    @Transactional
    public LeaveRequestDto reviewLeave(Long leaveId, LeaveReviewDto dto) {
        LeaveRequest leave = leaveRequestRepository.findById(leaveId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found with id: " + leaveId));

        if (leave.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("This leave request has already been " + leave.getStatus().name() + ".");
        }

        RequestStatus newStatus;
        try {
            newStatus = RequestStatus.valueOf(dto.getStatus().trim().toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Invalid status. Use APPROVED or REJECTED.");
        }

        if (newStatus != RequestStatus.APPROVED && newStatus != RequestStatus.REJECTED) {
            throw new BadRequestException("Review status must be APPROVED or REJECTED.");
        }

        // Approve කිරීමට පෙර Leave Balance නැවත පරීක්ෂා කිරීම
        if (newStatus == RequestStatus.APPROVED) {
            PayrollRecord lockedPayroll = payrollRecordRepository
                    .findByUserIdAndPayrollYearAndPayrollMonth(leave.getUser().getId(), leave.getStartDate().getYear(), leave.getStartDate().getMonthValue())
                    .orElse(null);
            if (lockedPayroll != null && lockedPayroll.getStatus() != PayrollStatus.DRAFT) {
                throw new BadRequestException("Cannot approve leave for a month whose payroll is already " + lockedPayroll.getStatus().name() + ".");
            }
            LeaveBalanceDto balance = buildLeaveBalance(
                    leave.getUser(),
                    leave.getStartDate().getYear(),
                    leave.getStartDate().getMonthValue()
            );

            if (leave.getLeaveType() == LeaveType.MONTHLY_OFF && leave.getTotalDays() > balance.getRemainingMonthlyOffDays()) {
                throw new BadRequestException("Cannot approve: Employee only has " + balance.getRemainingMonthlyOffDays() + " Monthly Off-Day(s) remaining for that month.");
            }
            if (leave.getLeaveType() == LeaveType.CASUAL && leave.getTotalDays() > balance.getRemainingCasualDays()) {
                throw new BadRequestException("Cannot approve: Employee only has " + balance.getRemainingCasualDays() + " Casual leave day(s) remaining.");
            }
            if (leave.getLeaveType() == LeaveType.MEDICAL && leave.getTotalDays() > balance.getRemainingMedicalDays()) {
                throw new BadRequestException("Cannot approve: Employee only has " + balance.getRemainingMedicalDays() + " Medical leave day(s) remaining.");
            }

            // Full-day leave එකක් Approve වූ විට Attendance Table එකට ON_LEAVE ලෙස Sync කිරීම
            if (leave.getTotalDays() >= 1.0) {
                syncAttendanceAsOnLeave(leave.getUser(), leave.getStartDate(), leave.getEndDate());
            }
        }

        leave.setStatus(newStatus);
        if (dto.getAdminRemarks() != null && !dto.getAdminRemarks().trim().isEmpty()) {
            leave.setAdminRemarks(dto.getAdminRemarks().trim());
        } else {
            leave.setAdminRemarks(null);
        }

        LeaveRequest saved = leaveRequestRepository.save(leave);
        return mapToDto(saved);
    }

    private void syncAttendanceAsOnLeave(User user, LocalDate startDate, LocalDate endDate) {
        LocalDate current = startDate;
        while (!current.isAfter(endDate)) {
            Attendance existing = attendanceRepository.findByUserIdAndDate(user.getId(), current).orElse(null);

            if (existing == null) {
                Attendance onLeaveRecord = Attendance.builder()
                        .user(user)
                        .date(current)
                        .workingHours(0.0)
                        .overtimeHours(0.0)
                        .locationValid(true)
                        .status(AttendanceStatus.ON_LEAVE)
                        .build();
                attendanceRepository.save(onLeaveRecord);
            } else if (existing.getCheckInTime() == null && existing.getStatus() == AttendanceStatus.ABSENT) {
                existing.setStatus(AttendanceStatus.ON_LEAVE);
                attendanceRepository.save(existing);
            }

            current = current.plusDays(1);
        }
    }

    private LeaveBalanceDto buildLeaveBalance(User user, int year, int month) {
        SalaryStructure structure = salaryStructureRepository.findByUserId(user.getId()).orElse(null);

        boolean configured = structure != null;
        String empType = configured ? structure.getEmploymentType().name() : "NOT_SET";
        int monthlyOffQuota = (configured && structure.getEmploymentType() == EmploymentType.PERMANENT) ? MONTHLY_FREE_OFF_DAYS : 0;
        int casualQuota = configured ? structure.getAnnualCasualLeaveQuota() : 0;
        int medicalQuota = configured ? structure.getAnnualMedicalLeaveQuota() : 0;

        LocalDate yearStart = LocalDate.of(year, 1, 1);
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        List<LeaveRequest> yearlyLeaves = leaveRequestRepository.findByUserIdAndStartDateBetween(user.getId(), yearStart, yearEnd);

        double usedMonthlyOff = 0.0;
        double pendingMonthlyOff = 0.0;
        double usedCasual = 0.0;
        double pendingCasual = 0.0;
        double usedMedical = 0.0;
        double pendingMedical = 0.0;
        double usedNoPay = 0.0;

        for (LeaveRequest lr : yearlyLeaves) {
            double days = lr.getTotalDays() != null ? lr.getTotalDays() : 0.0;
            boolean isTargetMonth = lr.getStartDate() != null && lr.getStartDate().getMonthValue() == month;

            if (lr.getStatus() == RequestStatus.APPROVED) {
                if (lr.getLeaveType() == LeaveType.MONTHLY_OFF && isTargetMonth) {
                    usedMonthlyOff += days;
                } else if (lr.getLeaveType() == LeaveType.CASUAL) {
                    usedCasual += days;
                } else if (lr.getLeaveType() == LeaveType.MEDICAL) {
                    usedMedical += days;
                } else if (lr.getLeaveType() == LeaveType.NO_PAY) {
                    usedNoPay += days;
                }
            } else if (lr.getStatus() == RequestStatus.PENDING) {
                if (lr.getLeaveType() == LeaveType.MONTHLY_OFF && isTargetMonth) {
                    pendingMonthlyOff += days;
                } else if (lr.getLeaveType() == LeaveType.CASUAL) {
                    pendingCasual += days;
                } else if (lr.getLeaveType() == LeaveType.MEDICAL) {
                    pendingMedical += days;
                }
            }
        }

        return LeaveBalanceDto.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .year(year)
                .month(month)
                .employmentType(empType)
                .salaryStructureConfigured(configured)
                .monthlyFreeOffDays(monthlyOffQuota)
                .usedMonthlyOffDays(usedMonthlyOff)
                .pendingMonthlyOffDays(pendingMonthlyOff)
                .remainingMonthlyOffDays(Math.max(0.0, monthlyOffQuota - usedMonthlyOff))
                .annualCasualQuota(casualQuota)
                .usedCasualDays(usedCasual)
                .pendingCasualDays(pendingCasual)
                .remainingCasualDays(Math.max(0.0, casualQuota - usedCasual))
                .annualMedicalQuota(medicalQuota)
                .usedMedicalDays(usedMedical)
                .pendingMedicalDays(pendingMedical)
                .remainingMedicalDays(Math.max(0.0, medicalQuota - usedMedical))
                .usedNoPayDays(usedNoPay)
                .build();
    }

    private List<LeaveRequestDto> mapListToDto(List<LeaveRequest> list) {
        List<LeaveRequestDto> dtoList = new ArrayList<>();
        for (LeaveRequest lr : list) {
            dtoList.add(mapToDto(lr));
        }
        return dtoList;
    }

    private LeaveRequestDto mapToDto(LeaveRequest lr) {
        return LeaveRequestDto.builder()
                .id(lr.getId())
                .userId(lr.getUser().getId())
                .fullName(lr.getUser().getFullName())
                .username(lr.getUser().getUsername())
                .designation(lr.getUser().getDesignation() != null ? lr.getUser().getDesignation().name() : "")
                .leaveType(lr.getLeaveType() != null ? lr.getLeaveType().name() : "")
                .startDate(lr.getStartDate())
                .endDate(lr.getEndDate())
                .totalDays(lr.getTotalDays())
                .reason(lr.getReason())
                .status(lr.getStatus() != null ? lr.getStatus().name() : "")
                .adminRemarks(lr.getAdminRemarks())
                .requestedAt(lr.getRequestedAt())
                .build();
    }
}