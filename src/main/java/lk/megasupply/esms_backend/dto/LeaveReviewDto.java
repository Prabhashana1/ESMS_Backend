package lk.megasupply.esms_backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class LeaveReviewDto {

    @NotBlank(message = "Review status is required (APPROVED or REJECTED).")
    private String status;

    @Size(max = 255, message = "Admin remarks cannot exceed 255 characters.")
    private String adminRemarks;
}