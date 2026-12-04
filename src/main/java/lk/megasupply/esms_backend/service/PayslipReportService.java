package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.PayslipLineDto;
import lk.megasupply.esms_backend.entity.PayrollRecord;
import lk.megasupply.esms_backend.entity.SalaryStructure;
import lk.megasupply.esms_backend.entity.User;
import lk.megasupply.esms_backend.enums.EmploymentType;
import lk.megasupply.esms_backend.util.EncryptionUtil;
import lombok.RequiredArgsConstructor;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.engine.util.JRLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PayslipReportService {

    private final EncryptionUtil encryptionUtil;


    public byte[] generatePayslipPdf(PayrollRecord record, SalaryStructure structure) {
        try {
            // Pre-compiled Payslip.jasper file එක Load කිරීම (try-with-resources මඟින් stream එක ආරක්ෂිතව වැසේ)
            ClassPathResource resource = new ClassPathResource("reports/Payslip.jasper");
            JasperReport jasperReport;
            try (InputStream reportStream = resource.getInputStream()) {
                jasperReport = (JasperReport) JRLoader.loadObject(reportStream);
            }

            User user = record.getUser();
            String monthName = Month.of(record.getPayrollMonth()).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
            String payPeriod = monthName + " " + record.getPayrollYear();
            String payslipNo = String.format("ESMS-%d-%02d-%04d", record.getPayrollYear(), record.getPayrollMonth(), record.getId());
            String generatedDate = record.getGeneratedAt() != null
                    ? record.getGeneratedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
                    : "-";

            // Decrypt & Mask Bank Account Number (Privacy Best Practice on Printed Payslips)
            String maskedAccount = "Not Set";
            if (structure != null && structure.getAccountNumber() != null && !structure.getAccountNumber().isEmpty()) {
                String plain = encryptionUtil.decrypt(structure.getAccountNumber());
                maskedAccount = maskAccountNumber(plain);
            }

            BigDecimal totalDeductions = safe(record.getNoPayDeduction())
                    .add(safe(record.getEpfEmployee8()))
                    .add(safe(record.getSalaryAdvanceDeduction()));

            // 1. Report Parameters
            Map<String, Object> params = new HashMap<>();
            params.put("payslipNo", payslipNo);
            params.put("payPeriod", payPeriod);
            params.put("generatedDate", generatedDate);
            params.put("payrollStatus", record.getStatus() != null ? record.getStatus().name() : "DRAFT");

            params.put("employeeName", user.getFullName());
            params.put("username", user.getUsername());
            params.put("nicNumber", user.getNicNumber());
            params.put("designation", user.getDesignation() != null ? formatEnum(user.getDesignation().name()) : "-");
            params.put("employmentType", structure != null ? formatEnum(structure.getEmploymentType().name()) : "-");

            params.put("bankName", (structure != null && structure.getBankName() != null && !structure.getBankName().isBlank()) ? structure.getBankName() : "Cash / Not Set");
            params.put("bankBranch", (structure != null && structure.getBankBranch() != null && !structure.getBankBranch().isBlank()) ? structure.getBankBranch() : "-");
            params.put("accountNumber", maskedAccount);
            params.put("epfEligibleText", (structure != null && structure.isEpfEtfEligible()) ? "Eligible (8% / 12% / 3%)" : "Not Applicable");

            params.put("totalWorkingDays", String.valueOf(record.getTotalWorkingDays()));
            params.put("presentDays", formatDays(record.getPresentDays()));
            params.put("paidLeaveDays", formatDays(record.getPaidLeaveDays()));
            params.put("noPayDays", formatDays(record.getNoPayDays()));
            params.put("totalOvertimeHours", formatDays(record.getTotalOvertimeHours()));

            params.put("grossSalary", formatMoney(record.getGrossSalary()));
            params.put("totalDeductions", formatMoney(totalDeductions));
            params.put("netSalary", formatMoney(record.getNetSalary()));

            params.put("epfLiableSalary", formatMoney(record.getEpfLiableSalary()));
            params.put("epfEmployer12", formatMoney(record.getEpfEmployer12()));
            params.put("etfEmployer3", formatMoney(record.getEtfEmployer3()));

            // 2. Dynamic Earnings & Deductions Line Items (JavaBean DataSource)
            boolean isDailyWage = structure != null && structure.getEmploymentType() == EmploymentType.DAILY_WAGE;
            String basePayLabel = isDailyWage
                    ? "Daily Wage Earnings (" + formatDays(record.getPresentDays()) + " days)"
                    : "Basic Monthly Salary";

            List<PayslipLineDto> lines = new ArrayList<>();
            lines.add(new PayslipLineDto(
                    basePayLabel,
                    formatMoney(record.getBasicOrDailyEarnings()),
                    "No-Pay Deduction (" + formatDays(record.getNoPayDays()) + " days)",
                    formatMoney(record.getNoPayDeduction())
            ));
            lines.add(new PayslipLineDto(
                    "Overtime Pay (" + formatDays(record.getTotalOvertimeHours()) + " hrs)",
                    formatMoney(record.getOvertimePay()),
                    "EPF Employee Contribution (8%)",
                    formatMoney(record.getEpfEmployee8())
            ));
            lines.add(new PayslipLineDto(
                    "Repair Allowance",
                    formatMoney(record.getRepairAllowance()),
                    "Salary Advance Deduction",
                    formatMoney(record.getSalaryAdvanceDeduction())
            ));
            lines.add(new PayslipLineDto(
                    "Other Allowances",
                    formatMoney(record.getOtherAllowances()),
                    "",
                    ""
            ));

            JRBeanCollectionDataSource dataSource = new JRBeanCollectionDataSource(lines);
            JasperPrint jasperPrint = JasperFillManager.fillReport(jasperReport, params, dataSource);

            return JasperExportManager.exportReportToPdf(jasperPrint);

        } catch (Exception e) {
            throw new RuntimeException("Failed to generate Payslip PDF: " + e.getMessage(), e);
        }
    }

    private BigDecimal safe(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private String formatMoney(BigDecimal value) {
        return String.format(Locale.ENGLISH, "%,.2f", safe(value));
    }
    private String formatDays(Double value) {
        if (value == null) return "0.0";
        return String.format(Locale.ENGLISH, "%.1f", value);
    }

    private String formatEnum(String raw) {
        return raw.replace("_", " ");
    }

    private String maskAccountNumber(String accountNumber) {
        if (accountNumber.length() <= 4) {
            return accountNumber;
        }
        return "*".repeat(accountNumber.length() - 4) + accountNumber.substring(accountNumber.length() - 4);
    }
}