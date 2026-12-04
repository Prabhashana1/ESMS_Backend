package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.*;

import java.util.List;

public interface SalaryAdvanceService {

    // Employee Self-Service
    SalaryAdvanceDto requestAdvance(String username, SalaryAdvanceRequestDto dto);

    List<SalaryAdvanceDto> getMyAdvances(String username);

    SalaryAdvanceSummaryDto getMyAdvanceSummary(String username, int year, int month);

    void cancelMyAdvance(String username, Long advanceId);

    // Owner Management
    List<SalaryAdvanceDto> getAllAdvances(String status);

    SalaryAdvanceSummaryDto getUserAdvanceSummary(Long userId, int year, int month);

    SalaryAdvanceDto createByOwner(OwnerSalaryAdvanceCreateDto dto);

    SalaryAdvanceDto reviewAdvance(Long advanceId, SalaryAdvanceReviewDto dto);
}