package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiWellbeingAdviceDto {
    private String source; // "GEMINI_AI" or "BUILT_IN_AI"
    private int flaggedStaffCount;
    private double teamAverageOtHours;
    private String advice;
}