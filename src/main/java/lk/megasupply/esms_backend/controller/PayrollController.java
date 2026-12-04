package lk.megasupply.esms_backend.controller;

import jakarta.validation.Valid;
import lk.megasupply.esms_backend.dto.PayrollAllowanceUpdateDto;
import lk.megasupply.esms_backend.dto.PayrollGenerateRequestDto;
import lk.megasupply.esms_backend.dto.PayrollRecordDto;
import lk.megasupply.esms_backend.dto.PayrollStatusUpdateDto;
import lk.megasupply.esms_backend.service.PayrollService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payroll")
@RequiredArgsConstructor
public class PayrollController {

    private final PayrollService payrollService;

    // OWNER: Generate (or refresh DRAFT) monthly payroll
    @PostMapping("/generate")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<List<PayrollRecordDto>> generateMonthlyPayroll(
            @Valid @RequestBody PayrollGenerateRequestDto dto) {
        return ResponseEntity.ok(payrollService.generateMonthlyPayroll(dto.getYear(), dto.getMonth()));
    }

    // OWNER: Month-wise payroll sheet with optional status filter
    @GetMapping
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<List<PayrollRecordDto>> getMonthlyPayroll(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(payrollService.getMonthlyPayroll(year, month, status));
    }

    // OWNER: Update Repair & Other Allowances (DRAFT only)
    @PutMapping("/{id}/allowances")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<PayrollRecordDto> updateAllowances(
            @PathVariable Long id,
            @Valid @RequestBody PayrollAllowanceUpdateDto dto) {
        return ResponseEntity.ok(payrollService.updateAllowances(id, dto));
    }

    // OWNER: Transition payroll status (DRAFT -> CONFIRMED -> PAID)
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<PayrollRecordDto> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody PayrollStatusUpdateDto dto) {
        return ResponseEntity.ok(payrollService.updateStatus(id, dto));
    }

    // OWNER: Confirm all DRAFT records for a month
    @PatchMapping("/confirm-all")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<List<PayrollRecordDto>> confirmAllDrafts(
            @RequestParam int year,
            @RequestParam int month) {
        return ResponseEntity.ok(payrollService.confirmAllDrafts(year, month));
    }

    // EMPLOYEE / OWNER: Own released payslips (with optional year/month filter)
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<List<PayrollRecordDto>> getMyPayslips(
            Authentication authentication,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return ResponseEntity.ok(payrollService.getMyPayslips(authentication.getName(), year, month));
    }

    // OWNER & EMPLOYEE: Download / Preview A4 JasperReports PDF Payslip
    @GetMapping("/{id}/payslip")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<byte[]> downloadPayslipPdf(
            @PathVariable Long id,
            Authentication authentication) {

        boolean isOwner = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_OWNER"));

        byte[] pdfBytes = payrollService.getPayslipPdf(id, authentication.getName(), isOwner);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"Payslip_" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }
}