package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.PayrollAllowanceUpdateDto;
import lk.megasupply.esms_backend.dto.PayrollRecordDto;
import lk.megasupply.esms_backend.dto.PayrollStatusUpdateDto;

import java.util.List;

public interface PayrollService {

    // OWNER: Generate (or refresh DRAFT) monthly payroll for all configured active employees
    List<PayrollRecordDto> generateMonthlyPayroll(int year, int month);

    // OWNER: View payroll sheet filtered by Year, Month & optional Status
    List<PayrollRecordDto> getMonthlyPayroll(int year, int month, String status);

    // OWNER: Edit Repair & Other Allowances on a DRAFT payroll
    PayrollRecordDto updateAllowances(Long id, PayrollAllowanceUpdateDto dto);

    // OWNER: Change status (DRAFT -> CONFIRMED -> PAID)
    PayrollRecordDto updateStatus(Long id, PayrollStatusUpdateDto dto);

    // OWNER: Confirm all DRAFT records for a month at once
    List<PayrollRecordDto> confirmAllDrafts(int year, int month);

    // EMPLOYEE / OWNER: View own CONFIRMED & PAID payslips (with optional year/month filter)
    List<PayrollRecordDto> getMyPayslips(String username, Integer year, Integer month);

    // Generate A4 JasperReports PDF with strict Role/Owner authorization
    byte[] getPayslipPdf(Long payrollId, String requestingUsername, boolean isOwner);
}