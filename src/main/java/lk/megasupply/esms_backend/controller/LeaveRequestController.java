package lk.megasupply.esms_backend.controller;

import jakarta.validation.Valid;
import lk.megasupply.esms_backend.dto.LeaveBalanceDto;
import lk.megasupply.esms_backend.dto.LeaveRequestCreateDto;
import lk.megasupply.esms_backend.dto.LeaveRequestDto;
import lk.megasupply.esms_backend.dto.LeaveReviewDto;
import lk.megasupply.esms_backend.service.LeaveRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/leaves")
@RequiredArgsConstructor
public class LeaveRequestController {

    private final LeaveRequestService leaveRequestService;

    @PostMapping
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<LeaveRequestDto> applyLeave(
            Authentication authentication,
            @Valid @RequestBody LeaveRequestCreateDto dto) {
        return new ResponseEntity<>(leaveRequestService.applyLeave(authentication.getName(), dto), HttpStatus.CREATED);
    }

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<List<LeaveRequestDto>> getMyLeaves(Authentication authentication) {
        return ResponseEntity.ok(leaveRequestService.getMyLeaves(authentication.getName()));
    }


    @GetMapping("/my-balance")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<LeaveBalanceDto> getMyBalance(
            Authentication authentication,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        LocalDate now = LocalDate.now();
        int targetYear = (year != null) ? year : now.getYear();
        int targetMonth = (month != null) ? month : now.getMonthValue();
        return ResponseEntity.ok(leaveRequestService.getMyLeaveBalance(authentication.getName(), targetYear, targetMonth));
    }


    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<Void> cancelMyLeave(
            Authentication authentication,
            @PathVariable Long id) {
        leaveRequestService.cancelMyLeave(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }


    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<List<LeaveRequestDto>> getAllLeaves(
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(leaveRequestService.getAllLeaves(status));
    }


    @GetMapping("/balance/{userId}")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<LeaveBalanceDto> getUserBalance(
            @PathVariable Long userId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        LocalDate now = LocalDate.now();
        int targetYear = (year != null) ? year : now.getYear();
        int targetMonth = (month != null) ? month : now.getMonthValue();
        return ResponseEntity.ok(leaveRequestService.getUserLeaveBalance(userId, targetYear, targetMonth));
    }


    @PatchMapping("/{id}/review")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<LeaveRequestDto> reviewLeave(
            @PathVariable Long id,
            @Valid @RequestBody LeaveReviewDto dto) {
        return ResponseEntity.ok(leaveRequestService.reviewLeave(id, dto));
    }
}