package lk.megasupply.esms_backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PayslipLineDto {
    private String earningLabel;
    private String earningAmount;
    private String deductionLabel;
    private String deductionAmount;
}