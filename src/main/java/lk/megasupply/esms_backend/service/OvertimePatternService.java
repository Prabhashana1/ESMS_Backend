package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.AiWellbeingAdviceDto;
import lk.megasupply.esms_backend.dto.OvertimeFatigueAlertDto;

import java.util.List;

public interface OvertimePatternService {

    // UC-14: Detect 14-day overtime & late-shift fatigue patterns
    List<OvertimeFatigueAlertDto> detectOvertimePatterns(boolean onlyFlagged);

    // Generate AI Well-being & Fair Shift Rotation Plan (Gemini AI + Built-in Fallback)
    AiWellbeingAdviceDto generateWellbeingAdvice();
}