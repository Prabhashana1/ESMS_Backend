package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SalaryAdvanceReviewDto {

    @NotBlank(message = "Status is required (APPROVED or REJECTED).")
    private String status;
}