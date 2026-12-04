package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SalaryAdvanceDto {
    private Long id;
    private Long userId;
    private String fullName;
    private String username;
    private String designation;
    private BigDecimal amount;
    private LocalDate advanceDate;
    private int deductionYear;
    private int deductionMonth;
    private String reason;
    private String status;
    private LocalDateTime createdAt;
}