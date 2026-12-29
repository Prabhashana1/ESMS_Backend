package lk.megasupply.esms_backend.service.impl;

import lk.megasupply.esms_backend.dto.AttendanceDto;
import lk.megasupply.esms_backend.dto.AttendancePunchRequestDto;
import lk.megasupply.esms_backend.dto.ManualAttendanceRequestDto;
import lk.megasupply.esms_backend.entity.Attendance;
import lk.megasupply.esms_backend.entity.PayrollRecord;
import lk.megasupply.esms_backend.entity.ShopLocation;
import lk.megasupply.esms_backend.entity.User;
import lk.megasupply.esms_backend.enums.AttendanceStatus;
import lk.megasupply.esms_backend.enums.PayrollStatus;
import lk.megasupply.esms_backend.exception.BadRequestException;
import lk.megasupply.esms_backend.exception.ResourceNotFoundException;
import lk.megasupply.esms_backend.repository.AttendanceRepository;
import lk.megasupply.esms_backend.repository.PayrollRecordRepository;
import lk.megasupply.esms_backend.repository.ShopLocationRepository;
import lk.megasupply.esms_backend.repository.UserRepository;
import lk.megasupply.esms_backend.service.AttendanceService;
import lk.megasupply.esms_backend.util.GeoLocationUtil;
import lk.megasupply.esms_backend.dto.ShopHolidayRequestDto;
import lk.megasupply.esms_backend.entity.SalaryStructure;
import lk.megasupply.esms_backend.enums.EmploymentType;
import lk.megasupply.esms_backend.enums.Role;
import lk.megasupply.esms_backend.repository.SalaryStructureRepository;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AttendanceServiceImpl implements AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final UserRepository userRepository;
    private final PayrollRecordRepository payrollRecordRepository;
    private final ShopLocationRepository shopLocationRepository;
    private final SalaryStructureRepository salaryStructureRepository;

    // Grace period limit: 08:45 AM
    private static final LocalTime LATE_THRESHOLD = LocalTime.of(8, 45);
    private static final double STANDARD_WORK_HOURS = 8.0;

    @Override
    @Transactional
    public AttendanceDto checkIn(String username, AttendancePunchRequestDto punchDto) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        // 1. Mandatory geo-fence location validation
        validateWithinShopRadius(punchDto.getLatitude(), punchDto.getLongitude());

        LocalDate today = LocalDate.now();

        PayrollRecord lockedPayroll = payrollRecordRepository
                .findByUserIdAndPayrollYearAndPayrollMonth(user.getId(), today.getYear(), today.getMonthValue())
                .orElse(null);
        if (lockedPayroll != null && lockedPayroll.getStatus() != PayrollStatus.DRAFT) {
            throw new BadRequestException("Cannot mark attendance for a month whose payroll is already " + lockedPayroll.getStatus().name() + ".");
        }

        LocalTime now = LocalTime.now();

        Attendance attendance = attendanceRepository.findByUserIdAndDate(user.getId(), today)
                .orElse(null);

        if (attendance != null && attendance.getStatus() == AttendanceStatus.ON_LEAVE) {
            throw new BadRequestException("You are on approved leave today. Contact the Owner if you need to change this.");
        }

        if (attendance != null && attendance.getStatus() == AttendanceStatus.HOLIDAY) {
            throw new BadRequestException("Today is marked as a Paid Shop Holiday. Contact the Owner if you are working today.");
        }

        if (attendance != null && attendance.getCheckInTime() != null) {
            throw new BadRequestException("You have already checked in today at " + attendance.getCheckInTime());
        }

        if (attendance == null) {
            attendance = new Attendance();
            attendance.setUser(user);
            attendance.setDate(today);
        }

        attendance.setCheckInTime(now);
        attendance.setCheckInLatitude(punchDto.getLatitude());
        attendance.setCheckInLongitude(punchDto.getLongitude());
        attendance.setLocationValid(true);

        if (now.isAfter(LATE_THRESHOLD)) {
            attendance.setStatus(AttendanceStatus.LATE);
        } else {
            attendance.setStatus(AttendanceStatus.ON_TIME);
        }

        Attendance saved = attendanceRepository.save(attendance);
        return mapToDto(saved);
    }

    @Override
    @Transactional
    public AttendanceDto checkOut(String username, AttendancePunchRequestDto punchDto) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));

        // 1. Mandatory geo-fence location validation for check-out
        validateWithinShopRadius(punchDto.getLatitude(), punchDto.getLongitude());

        LocalDate today = LocalDate.now();

        PayrollRecord lockedPayroll = payrollRecordRepository
                .findByUserIdAndPayrollYearAndPayrollMonth(user.getId(), today.getYear(), today.getMonthValue())
                .orElse(null);
        if (lockedPayroll != null && lockedPayroll.getStatus() != PayrollStatus.DRAFT) {
            throw new BadRequestException("Cannot mark attendance for a month whose payroll is already " + lockedPayroll.getStatus().name() + ".");
        }

        LocalTime now = LocalTime.now();

        Attendance attendance = attendanceRepository.findByUserIdAndDate(user.getId(), today)
                .orElseThrow(() -> new BadRequestException("No check-in record found for today. Please check in first."));

        if (attendance.getCheckInTime() == null) {
            throw new BadRequestException("You have not checked in today.");
        }

        if (attendance.getCheckOutTime() != null) {
            throw new BadRequestException("You have already checked out today at " + attendance.getCheckOutTime());
        }

        long minutesWorked = Duration.between(attendance.getCheckInTime(), now).toMinutes();
        if (minutesWorked < 0) {
            throw new BadRequestException("Check-out time cannot be earlier than check-in time.");
        }

        attendance.setCheckOutTime(now);
        attendance.setCheckOutLatitude(punchDto.getLatitude());
        attendance.setCheckOutLongitude(punchDto.getLongitude());
        attendance.setLocationValid(true);

        double hoursWorked = Math.round((minutesWorked / 60.0) * 100.0) / 100.0;
        attendance.setWorkingHours(hoursWorked);

        if (hoursWorked < 4.0) {
            attendance.setStatus(AttendanceStatus.HALF_DAY);
        }

        if (hoursWorked > STANDARD_WORK_HOURS) {
            double ot = Math.round((hoursWorked - STANDARD_WORK_HOURS) * 100.0) / 100.0;
            attendance.setOvertimeHours(ot);
        } else {
            attendance.setOvertimeHours(0.0);
        }

        Attendance saved = attendanceRepository.save(attendance);
        return mapToDto(saved);
    }

    private void validateWithinShopRadius(Double employeeLat, Double employeeLng) {
        if (employeeLat == null || employeeLng == null) {
            throw new BadRequestException("GPS location is required to mark attendance. Please enable location access.");
        }

        ShopLocation shopLocation = shopLocationRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new BadRequestException("Shop location has not been configured by the Owner yet. Please contact the Owner."));

        double distanceMeters = GeoLocationUtil.calculateDistanceInMeters(
                shopLocation.getLatitude(),
                shopLocation.getLongitude(),
                employeeLat,
                employeeLng
        );

        if (distanceMeters > shopLocation.getRadiusMeters()) {
            throw new BadRequestException(String.format(
                    "You are outside the allowed shop boundary! Your distance from %s is %.0f meters (Allowed radius: %.0f meters).",
                    shopLocation.getShopName(),
                    distanceMeters,
                    shopLocation.getRadiusMeters()
            ));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AttendanceDto getTodayAttendance(String username) {
        Attendance attendance = attendanceRepository.findByUserUsernameAndDate(username, LocalDate.now())
                .orElse(null);
        return attendance != null ? mapToDto(attendance) : null;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttendanceDto> getMyMonthlyAttendance(String username, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<Attendance> list = attendanceRepository.findByUserUsernameAndDateBetweenOrderByDateDesc(username, start, end);
        return mapListToDto(list);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttendanceDto> getDailyAttendance(LocalDate date) {
        List<Attendance> list = attendanceRepository.findByDate(date);
        return mapListToDto(list);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttendanceDto> getUserMonthlyAttendance(Long userId, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<Attendance> list = attendanceRepository.findByUserIdAndDateBetweenOrderByDateDesc(userId, start, end);
        return mapListToDto(list);
    }

    @Override
    @Transactional
    public AttendanceDto manualMark(ManualAttendanceRequestDto dto) {
        User user = userRepository.findById(dto.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + dto.getUserId()));

        PayrollRecord lockedPayroll = payrollRecordRepository
                .findByUserIdAndPayrollYearAndPayrollMonth(user.getId(), dto.getDate().getYear(), dto.getDate().getMonthValue())
                .orElse(null);
        if (lockedPayroll != null && lockedPayroll.getStatus() != PayrollStatus.DRAFT) {
            throw new BadRequestException("Cannot modify attendance for a month whose payroll is already " + lockedPayroll.getStatus().name() + ".");
        }

        Attendance attendance = attendanceRepository.findByUserIdAndDate(dto.getUserId(), dto.getDate())
                .orElse(new Attendance());

        attendance.setUser(user);
        attendance.setDate(dto.getDate());
        attendance.setLocationValid(false);

        AttendanceStatus status;
        try {
            status = dto.getStatus() != null ? AttendanceStatus.valueOf(dto.getStatus().toUpperCase()) : AttendanceStatus.ON_TIME;
        } catch (Exception e) {
            throw new BadRequestException("Invalid status provided. Use ON_TIME, LATE, HALF_DAY, ABSENT, ON_LEAVE, or HOLIDAY.");
        }
        if (status == AttendanceStatus.ABSENT || status == AttendanceStatus.ON_LEAVE || status == AttendanceStatus.HOLIDAY) {
            attendance.setCheckInTime(null);
            attendance.setCheckOutTime(null);
            attendance.setWorkingHours(0.0);
            attendance.setOvertimeHours(0.0);
            attendance.setStatus(status);
        } else {
            attendance.setCheckInTime(dto.getCheckInTime());
            attendance.setCheckOutTime(dto.getCheckOutTime());

            if (dto.getCheckInTime() != null && dto.getCheckOutTime() != null) {
                if (dto.getCheckOutTime().isBefore(dto.getCheckInTime())) {
                    throw new BadRequestException("Check-out time cannot be before check-in time.");
                }
                long minutes = Duration.between(dto.getCheckInTime(), dto.getCheckOutTime()).toMinutes();
                double hours = Math.round((minutes / 60.0) * 100.0) / 100.0;
                attendance.setWorkingHours(hours);

                if (hours > STANDARD_WORK_HOURS) {
                    attendance.setOvertimeHours(Math.round((hours - STANDARD_WORK_HOURS) * 100.0) / 100.0);
                } else {
                    attendance.setOvertimeHours(0.0);
                }
            } else {
                attendance.setWorkingHours(0.0);
                attendance.setOvertimeHours(0.0);
            }
            attendance.setStatus(status);
        }

        Attendance saved = attendanceRepository.save(attendance);
        return mapToDto(saved);
    }


    @Override
    @Transactional
    public Map<String, Object> markShopHoliday(ShopHolidayRequestDto dto) {
        LocalDate start = dto.getStartDate();
        LocalDate end = dto.getEndDate();

        if (end.isBefore(start)) {
            throw new BadRequestException("End date cannot be earlier than start date.");
        }
        long totalDays = ChronoUnit.DAYS.between(start, end) + 1;
        if (totalDays > 14) {
            throw new BadRequestException("You can mark up to 14 holiday days at a time.");
        }

        // Select active permanent employees only (daily wage staff are not paid for closed days)
        List<User> permanentStaff = new ArrayList<>();
        for (SalaryStructure ss : salaryStructureRepository.findAll()) {
            if (ss.getUser() != null
                    && ss.getUser().isActive()
                    && ss.getUser().getRole() == Role.EMPLOYEE
                    && ss.getEmploymentType() == EmploymentType.PERMANENT) {
                permanentStaff.add(ss.getUser());
            }
        }

        if (permanentStaff.isEmpty()) {
            throw new BadRequestException("No active Permanent employees with configured salary structures found.");
        }

        int markedCount = 0;
        LocalDate current = start;
        while (!current.isAfter(end)) {
            for (User emp : permanentStaff) {
                PayrollRecord lockedPayroll = payrollRecordRepository
                        .findByUserIdAndPayrollYearAndPayrollMonth(emp.getId(), current.getYear(), current.getMonthValue())
                        .orElse(null);
                if (lockedPayroll != null && lockedPayroll.getStatus() != PayrollStatus.DRAFT) {
                    throw new BadRequestException("Cannot mark shop holiday for " + current.getYear() + "-"
                            + String.format("%02d", current.getMonthValue()) + " because payroll is already "
                            + lockedPayroll.getStatus().name() + ".");
                }

                Attendance existing = attendanceRepository.findByUserIdAndDate(emp.getId(), current).orElse(null);
                if (existing == null) {
                    Attendance holidayRecord = Attendance.builder()
                            .user(emp)
                            .date(current)
                            .workingHours(0.0)
                            .overtimeHours(0.0)
                            .locationValid(false)
                            .status(AttendanceStatus.HOLIDAY)
                            .build();
                    attendanceRepository.save(holidayRecord);
                    markedCount++;
                } else if (existing.getCheckInTime() == null && existing.getStatus() == AttendanceStatus.ABSENT) {
                    existing.setStatus(AttendanceStatus.HOLIDAY);
                    existing.setLocationValid(false);
                    attendanceRepository.save(existing);
                    markedCount++;
                }
            }
            current = current.plusDays(1);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("markedRecords", markedCount);
        result.put("permanentEmployeesCount", permanentStaff.size());
        result.put("daysCount", totalDays);
        result.put("message", "Marked Paid Shop Holiday for " + permanentStaff.size()
                + " permanent employee(s) across " + totalDays + " day(s) (" + markedCount + " record(s) saved).");
        return result;
    }

    private List<AttendanceDto> mapListToDto(List<Attendance> list) {
        List<AttendanceDto> dtoList = new ArrayList<>();
        for (Attendance a : list) {
            dtoList.add(mapToDto(a));
        }
        return dtoList;
    }

    private AttendanceDto mapToDto(Attendance attendance) {
        return AttendanceDto.builder()
                .id(attendance.getId())
                .userId(attendance.getUser().getId())
                .fullName(attendance.getUser().getFullName())
                .username(attendance.getUser().getUsername())
                .designation(attendance.getUser().getDesignation() != null ? attendance.getUser().getDesignation().name() : "")
                .date(attendance.getDate())
                .checkInTime(attendance.getCheckInTime())
                .checkOutTime(attendance.getCheckOutTime())
                .checkInLatitude(attendance.getCheckInLatitude())
                .checkInLongitude(attendance.getCheckInLongitude())
                .checkOutLatitude(attendance.getCheckOutLatitude())
                .checkOutLongitude(attendance.getCheckOutLongitude())
                .workingHours(attendance.getWorkingHours())
                .overtimeHours(attendance.getOvertimeHours())
                .status(attendance.getStatus() != null ? attendance.getStatus().name() : "")
                .locationValid(attendance.isLocationValid())
                .build();
    }
}