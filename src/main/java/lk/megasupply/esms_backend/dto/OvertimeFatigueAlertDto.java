package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OvertimeFatigueAlertDto {
    private Long userId;
    private String fullName;
    private String username;
    private String designation;

    // Built-in AI Risk Scoring (0 - 100)
    private int fatigueScore;
    private String riskLevel; // HIGH, MEDIUM, LOW

    // 14-Day Detected Overtime & Shift Metrics
    private int consecutiveOvertimeDays;
    private int consecutiveWorkDays;
    private int lateShiftCount;
    private double overtimeHoursLast14Days;
    private double teamAverageOvertime;

    // Detected Pattern Flags & Fair Shift Distribution Suggestion
    private List<String> detectedPatterns;
    private String suggestedReliefStaff;
    private String recommendation;
}