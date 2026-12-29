package lk.megasupply.esms_backend.controller;

import lk.megasupply.esms_backend.dto.AiWellbeingAdviceDto;
import lk.megasupply.esms_backend.dto.OvertimeFatigueAlertDto;
import lk.megasupply.esms_backend.service.OvertimePatternService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ai")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
public class OvertimePatternController {

    private final OvertimePatternService overtimePatternService;

    //Overtime Pattern & Fatigue Risk Detector
    @GetMapping("/overtime-patterns")
    public ResponseEntity<List<OvertimeFatigueAlertDto>> getOvertimePatterns(
            @RequestParam(defaultValue = "false") boolean onlyFlagged) {
        return ResponseEntity.ok(overtimePatternService.detectOvertimePatterns(onlyFlagged));
    }

    // Generate AI Well-being & Fair Shift Distribution Plan Gemini AI
    @PostMapping("/wellbeing-advice")
    public ResponseEntity<AiWellbeingAdviceDto> generateWellbeingAdvice() {
        return ResponseEntity.ok(overtimePatternService.generateWellbeingAdvice());
    }
}