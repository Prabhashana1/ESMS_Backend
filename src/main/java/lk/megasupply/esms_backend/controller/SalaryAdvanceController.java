package lk.megasupply.esms_backend.controller;

import jakarta.validation.Valid;
import lk.megasupply.esms_backend.dto.*;
import lk.megasupply.esms_backend.service.SalaryAdvanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/salary-advances")
@RequiredArgsConstructor
public class SalaryAdvanceController {

    private final SalaryAdvanceService salaryAdvanceService;

    // Employee තමන්ගේ Salary Advance එකක් ඉල්ලුම් කිරීම
    @PostMapping
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<SalaryAdvanceDto> requestAdvance(
            Authentication authentication,
            @Valid @RequestBody SalaryAdvanceRequestDto dto) {
        return new ResponseEntity<>(salaryAdvanceService.requestAdvance(authentication.getName(), dto), HttpStatus.CREATED);
    }

    // Employee ගේ තමන්ගේ Advances ඉතිහාසය
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<List<SalaryAdvanceDto>> getMyAdvances(Authentication authentication) {
        return ResponseEntity.ok(salaryAdvanceService.getMyAdvances(authentication.getName()));
    }

    // Employee ගේ මාසික Advance Limit සාරාංශය
    @GetMapping("/my-summary")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<SalaryAdvanceSummaryDto> getMySummary(
            Authentication authentication,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        LocalDate now = LocalDate.now();
        int targetYear = (year != null) ? year : now.getYear();
        int targetMonth = (month != null) ? month : now.getMonthValue();
        return ResponseEntity.ok(salaryAdvanceService.getMyAdvanceSummary(authentication.getName(), targetYear, targetMonth));
    }

    // Employee ගේ PENDING Advance Request එකක් Cancel කිරීම
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<Void> cancelMyAdvance(
            Authentication authentication,
            @PathVariable Long id) {
        salaryAdvanceService.cancelMyAdvance(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }

    // OWNER ONLY: සියලුම Salary Advances බැලීම
    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<List<SalaryAdvanceDto>> getAllAdvances(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(salaryAdvanceService.getAllAdvances(status));
    }

    // OWNER ONLY: ඕනෑම සේවකයෙකුගේ මාසික Advance Limit බැලීම
    @GetMapping("/summary/{userId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SalaryAdvanceSummaryDto> getUserSummary(
            @PathVariable Long userId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        LocalDate now = LocalDate.now();
        int targetYear = (year != null) ? year : now.getYear();
        int targetMonth = (month != null) ? month : now.getMonthValue();
        return ResponseEntity.ok(salaryAdvanceService.getUserAdvanceSummary(userId, targetYear, targetMonth));
    }

    // OWNER ONLY: කඩේදීම දෙන Cash Advance එකක් කෙලින්ම APPROVED ලෙස සටහන් කිරීම
    @PostMapping("/owner-create")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SalaryAdvanceDto> createByOwner(@Valid @RequestBody OwnerSalaryAdvanceCreateDto dto) {
        return new ResponseEntity<>(salaryAdvanceService.createByOwner(dto), HttpStatus.CREATED);
    }

    // OWNER ONLY: Pending Advance එකක් Approve හෝ Reject කිරීම
    @PatchMapping("/{id}/review")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<SalaryAdvanceDto> reviewAdvance(
            @PathVariable Long id,
            @Valid @RequestBody SalaryAdvanceReviewDto dto) {
        return ResponseEntity.ok(salaryAdvanceService.reviewAdvance(id, dto));
    }
}