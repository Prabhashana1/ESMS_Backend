package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeaveBalanceDto {
    private Long userId;
    private String fullName;
    private int year;
    private int month;
    private String employmentType;
    private boolean salaryStructureConfigured;

    // Monthly Paid Off-Days (Mega Supply Policy: 5 days/month for Permanent staff)
    private int monthlyFreeOffDays;
    private double usedMonthlyOffDays;
    private double pendingMonthlyOffDays;
    private double remainingMonthlyOffDays;

    // Annual Casual Leave
    private int annualCasualQuota;
    private double usedCasualDays;
    private double pendingCasualDays;
    private double remainingCasualDays;

    // Annual Medical Leave
    private int annualMedicalQuota;
    private double usedMedicalDays;
    private double pendingMedicalDays;
    private double remainingMedicalDays;

    // No-Pay Leaves Approved in the Year
    private double usedNoPayDays;
}