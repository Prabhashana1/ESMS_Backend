package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.AttendanceDto;
import lk.megasupply.esms_backend.dto.AttendancePunchRequestDto;
import lk.megasupply.esms_backend.dto.ManualAttendanceRequestDto;
import lk.megasupply.esms_backend.dto.ShopHolidayRequestDto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface AttendanceService {

    // Employee check-in and check-out with GPS location verification
    AttendanceDto checkIn(String username, AttendancePunchRequestDto punchDto);

    AttendanceDto checkOut(String username, AttendancePunchRequestDto punchDto);

    AttendanceDto getTodayAttendance(String username);

    List<AttendanceDto> getMyMonthlyAttendance(String username, int year, int month);

    // Owner-only attendance management methods
    List<AttendanceDto> getDailyAttendance(LocalDate date);

    List<AttendanceDto> getUserMonthlyAttendance(Long userId, int year, int month);

    AttendanceDto manualMark(ManualAttendanceRequestDto dto);

    Map<String, Object> markShopHoliday(ShopHolidayRequestDto dto);
}