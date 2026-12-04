package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.LeaveBalanceDto;
import lk.megasupply.esms_backend.dto.LeaveRequestCreateDto;
import lk.megasupply.esms_backend.dto.LeaveRequestDto;
import lk.megasupply.esms_backend.dto.LeaveReviewDto;

import java.util.List;

public interface LeaveRequestService {

    // Employee Self-Service Methods
    LeaveRequestDto applyLeave(String username, LeaveRequestCreateDto dto);

    List<LeaveRequestDto> getMyLeaves(String username);

    LeaveBalanceDto getMyLeaveBalance(String username, int year, int month);

    void cancelMyLeave(String username, Long leaveId);

    // Owner Management Methods
    List<LeaveRequestDto> getAllLeaves(String status);

    LeaveBalanceDto getUserLeaveBalance(Long userId, int year, int month);

    LeaveRequestDto reviewLeave(Long leaveId, LeaveReviewDto dto);
}