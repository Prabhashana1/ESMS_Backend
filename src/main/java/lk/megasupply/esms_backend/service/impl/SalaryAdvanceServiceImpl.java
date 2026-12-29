package lk.megasupply.esms_backend.service.impl;

import lk.megasupply.esms_backend.dto.*;
import lk.megasupply.esms_backend.entity.PayrollRecord;
import lk.megasupply.esms_backend.entity.SalaryAdvance;
import lk.megasupply.esms_backend.entity.SalaryStructure;
import lk.megasupply.esms_backend.entity.User;
import lk.megasupply.esms_backend.enums.EmploymentType;
import lk.megasupply.esms_backend.enums.RequestStatus;
import lk.megasupply.esms_backend.exception.BadRequestException;
import lk.megasupply.esms_backend.exception.ResourceNotFoundException;
import lk.megasupply.esms_backend.repository.PayrollRecordRepository;
import lk.megasupply.esms_backend.repository.SalaryAdvanceRepository;
import lk.megasupply.esms_backend.repository.SalaryStructureRepository;
import lk.megasupply.esms_backend.repository.UserRepository;
import lk.megasupply.esms_backend.service.SalaryAdvanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SalaryAdvanceServiceImpl implements SalaryAdvanceService {

    private final SalaryAdvanceRepository salaryAdvanceRepository;
    private final UserRepository userRepository;
    private final SalaryStructureRepository salaryStructureRepository;
    private final PayrollRecordRepository payrollRecordRepository;

    // Maximum monthly advance limit for permanent staff: 50% of basic salary
    private static final BigDecimal PERMANENT_MAX_RATIO = new BigDecimal("0.50");
    // Maximum monthly advance limit for daily wage staff: 10 times the daily rate
    private static final BigDecimal DAILY_WAGE_MAX_DAYS = BigDecimal.valueOf(10);

    @Override
    @Transactional
    public SalaryAdvanceDto requestAdvance(String username, SalaryAdvanceRequestDto dto) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        validateDeductionPeriod(dto.getDeductionYear(), dto.getDeductionMonth());
        validatePayrollNotProcessed(user, dto.getDeductionYear(), dto.getDeductionMonth());
        validateAmountAgainstLimit(user, dto.getAmount(), dto.getDeductionYear(), dto.getDeductionMonth(), true);

        SalaryAdvance advance = SalaryAdvance.builder()
                .user(user)
                .amount(dto.getAmount().setScale(2, RoundingMode.HALF_UP))
                .advanceDate(LocalDate.now())
                .deductionYear(dto.getDeductionYear())
                .deductionMonth(dto.getDeductionMonth())
                .reason(dto.getReason().trim())
                .status(RequestStatus.PENDING)
                .build();

        SalaryAdvance saved = salaryAdvanceRepository.save(advance);
        return mapToDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SalaryAdvanceDto> getMyAdvances(String username) {
        List<SalaryAdvance> list = salaryAdvanceRepository.findByUserUsernameOrderByCreatedAtDesc(username);
        return mapListToDto(list);
    }

    @Override
    @Transactional(readOnly = true)
    public SalaryAdvanceSummaryDto getMyAdvanceSummary(String username, int year, int month) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
        return buildSummary(user, year, month);
    }

    @Override
    @Transactional
    public void cancelMyAdvance(String username, Long advanceId) {
        SalaryAdvance advance = salaryAdvanceRepository.findById(advanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Salary advance not found with id: " + advanceId));

        if (!advance.getUser().getUsername().equals(username)) {
            throw new BadRequestException("You can only cancel your own salary advance requests.");
        }

        if (advance.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING advance requests can be cancelled.");
        }

        salaryAdvanceRepository.delete(advance);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SalaryAdvanceDto> getAllAdvances(String status) {
        List<SalaryAdvance> list;

        if (status != null && !status.trim().isEmpty() && !status.equalsIgnoreCase("ALL")) {
            RequestStatus requestStatus;
            try {
                requestStatus = RequestStatus.valueOf(status.trim().toUpperCase());
            } catch (Exception e) {
                throw new BadRequestException("Invalid status filter. Use PENDING, APPROVED, or REJECTED.");
            }
            list = salaryAdvanceRepository.findByStatusOrderByCreatedAtDesc(requestStatus);
        } else {
            list = salaryAdvanceRepository.findAllByOrderByCreatedAtDesc();
        }

        return mapListToDto(list);
    }

    @Override
    @Transactional(readOnly = true)
    public SalaryAdvanceSummaryDto getUserAdvanceSummary(Long userId, int year, int month) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return buildSummary(user, year, month);
    }

    @Override
    @Transactional
    public SalaryAdvanceDto createByOwner(OwnerSalaryAdvanceCreateDto dto) {
        User user = userRepository.findById(dto.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + dto.getUserId()));

        if (!user.isActive()) {
            throw new BadRequestException("Cannot record salary advance for an inactive employee.");
        }

        validateDeductionPeriod(dto.getDeductionYear(), dto.getDeductionMonth());
        validatePayrollNotProcessed(user, dto.getDeductionYear(), dto.getDeductionMonth());
        validateAmountAgainstLimit(user, dto.getAmount(), dto.getDeductionYear(), dto.getDeductionMonth(), false);

        LocalDate advanceDate = (dto.getAdvanceDate() != null) ? dto.getAdvanceDate() : LocalDate.now();

        SalaryAdvance advance = SalaryAdvance.builder()
                .user(user)
                .amount(dto.getAmount().setScale(2, RoundingMode.HALF_UP))
                .advanceDate(advanceDate)
                .deductionYear(dto.getDeductionYear())
                .deductionMonth(dto.getDeductionMonth())
                .reason(dto.getReason().trim())
                .status(RequestStatus.APPROVED)
                .build();

        SalaryAdvance saved = salaryAdvanceRepository.save(advance);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    public SalaryAdvanceDto reviewAdvance(Long advanceId, SalaryAdvanceReviewDto dto) {
        SalaryAdvance advance = salaryAdvanceRepository.findById(advanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Salary advance not found with id: " + advanceId));

        if (advance.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("This advance request has already been " + advance.getStatus().name() + ".");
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

        // Check payroll lock and advance limit before approving (rejection is always allowed)
        if (newStatus == RequestStatus.APPROVED) {
            validatePayrollNotProcessed(advance.getUser(), advance.getDeductionYear(), advance.getDeductionMonth());
            validateAmountAgainstLimit(
                    advance.getUser(),
                    advance.getAmount(),
                    advance.getDeductionYear(),
                    advance.getDeductionMonth(),
                    false
            );
        }

        advance.setStatus(newStatus);
        SalaryAdvance saved = salaryAdvanceRepository.save(advance);
        return mapToDto(saved);
    }

    // Payroll period lock: block advances if payroll is already generated for that month
    private void validatePayrollNotProcessed(User user, int year, int month) {
        PayrollRecord existingPayroll = payrollRecordRepository
                .findByUserIdAndPayrollYearAndPayrollMonth(user.getId(), year, month)
                .orElse(null);

        if (existingPayroll != null) {
            throw new BadRequestException(
                    "Payroll for " + year + "-" + String.format("%02d", month) +
                            " has already been processed (" + existingPayroll.getStatus().name() +
                            "). Salary advances cannot be deducted from this month. Please select a future month."
            );
        }
    }

    private void validateDeductionPeriod(int year, int month) {
        if (month < 1 || month > 12) {
            throw new BadRequestException("Deduction month must be between 1 and 12.");
        }
        YearMonth requested = YearMonth.of(year, month);
        YearMonth current = YearMonth.now();
        if (requested.isBefore(current)) {
            throw new BadRequestException("Deduction month cannot be in the past.");
        }
    }

    private void validateAmountAgainstLimit(User user, BigDecimal requestedAmount, int year, int month, boolean includePending) {
        if (requestedAmount == null || requestedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Advance amount must be greater than 0.");
        }

        SalaryAdvanceSummaryDto summary = buildSummary(user, year, month);
        if (!summary.isSalaryStructureConfigured()) {
            throw new BadRequestException("Salary structure is not configured for " + user.getFullName() + " yet. Please configure it first.");
        }

        BigDecimal alreadyUsed = includePending
                ? summary.getApprovedTotal().add(summary.getPendingTotal())
                : summary.getApprovedTotal();

        BigDecimal available = summary.getMaxMonthlyLimit().subtract(alreadyUsed);
        if (available.compareTo(BigDecimal.ZERO) < 0) {
            available = BigDecimal.ZERO;
        }

        if (requestedAmount.compareTo(available) > 0) {
            throw new BadRequestException(
                    "Advance exceeds monthly limit (Max: LKR " + summary.getMaxMonthlyLimit() +
                            "). Remaining available for " + year + "-" + String.format("%02d", month) +
                            ": LKR " + available.setScale(2, RoundingMode.HALF_UP) + "."
            );
        }
    }

    private SalaryAdvanceSummaryDto buildSummary(User user, int year, int month) {
        SalaryStructure structure = salaryStructureRepository.findByUserId(user.getId()).orElse(null);
        PayrollRecord payrollRecord = payrollRecordRepository
                .findByUserIdAndPayrollYearAndPayrollMonth(user.getId(), year, month)
                .orElse(null);

        boolean payrollLocked = payrollRecord != null;
        String payrollStatus = payrollLocked ? payrollRecord.getStatus().name() : "NONE";

        boolean configured = structure != null;
        String empType = configured ? structure.getEmploymentType().name() : "NOT_SET";
        BigDecimal maxLimit = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        if (configured) {
            if (structure.getEmploymentType() == EmploymentType.PERMANENT && structure.getBasicSalary() != null) {
                maxLimit = structure.getBasicSalary().multiply(PERMANENT_MAX_RATIO).setScale(2, RoundingMode.HALF_UP);
            } else if (structure.getEmploymentType() == EmploymentType.DAILY_WAGE && structure.getDailyRate() != null) {
                maxLimit = structure.getDailyRate().multiply(DAILY_WAGE_MAX_DAYS).setScale(2, RoundingMode.HALF_UP);
            }
        }

        List<SalaryAdvance> monthAdvances = salaryAdvanceRepository
                .findByUserIdAndDeductionYearAndDeductionMonth(user.getId(), year, month);

        BigDecimal approvedTotal = BigDecimal.ZERO;
        BigDecimal pendingTotal = BigDecimal.ZERO;

        for (SalaryAdvance adv : monthAdvances) {
            if (adv.getStatus() == RequestStatus.APPROVED) {
                approvedTotal = approvedTotal.add(adv.getAmount());
            } else if (adv.getStatus() == RequestStatus.PENDING) {
                pendingTotal = pendingTotal.add(adv.getAmount());
            }
        }

        BigDecimal remaining = payrollLocked
                ? BigDecimal.ZERO
                : maxLimit.subtract(approvedTotal).subtract(pendingTotal);
        if (remaining.compareTo(BigDecimal.ZERO) < 0) {
            remaining = BigDecimal.ZERO;
        }

        return SalaryAdvanceSummaryDto.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .year(year)
                .month(month)
                .employmentType(empType)
                .salaryStructureConfigured(configured)
                .payrollLocked(payrollLocked)
                .payrollStatus(payrollStatus)
                .maxMonthlyLimit(maxLimit)
                .approvedTotal(approvedTotal.setScale(2, RoundingMode.HALF_UP))
                .pendingTotal(pendingTotal.setScale(2, RoundingMode.HALF_UP))
                .remainingAvailable(remaining.setScale(2, RoundingMode.HALF_UP))
                .build();
    }

    private List<SalaryAdvanceDto> mapListToDto(List<SalaryAdvance> list) {
        List<SalaryAdvanceDto> dtoList = new ArrayList<>();
        for (SalaryAdvance adv : list) {
            dtoList.add(mapToDto(adv));
        }
        return dtoList;
    }

    private SalaryAdvanceDto mapToDto(SalaryAdvance adv) {
        return SalaryAdvanceDto.builder()
                .id(adv.getId())
                .userId(adv.getUser().getId())
                .fullName(adv.getUser().getFullName())
                .username(adv.getUser().getUsername())
                .designation(adv.getUser().getDesignation() != null ? adv.getUser().getDesignation().name() : "")
                .amount(adv.getAmount())
                .advanceDate(adv.getAdvanceDate())
                .deductionYear(adv.getDeductionYear())
                .deductionMonth(adv.getDeductionMonth())
                .reason(adv.getReason())
                .status(adv.getStatus() != null ? adv.getStatus().name() : "")
                .createdAt(adv.getCreatedAt())
                .build();
    }
}