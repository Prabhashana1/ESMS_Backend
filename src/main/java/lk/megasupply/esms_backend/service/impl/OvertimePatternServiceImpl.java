package lk.megasupply.esms_backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.megasupply.esms_backend.dto.AiWellbeingAdviceDto;
import lk.megasupply.esms_backend.dto.OvertimeFatigueAlertDto;
import lk.megasupply.esms_backend.entity.Attendance;
import lk.megasupply.esms_backend.entity.User;
import lk.megasupply.esms_backend.enums.AttendanceStatus;
import lk.megasupply.esms_backend.enums.Role;
import lk.megasupply.esms_backend.repository.AttendanceRepository;
import lk.megasupply.esms_backend.repository.UserRepository;
import lk.megasupply.esms_backend.service.OvertimePatternService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class OvertimePatternServiceImpl implements OvertimePatternService {

    private final UserRepository userRepository;
    private final AttendanceRepository attendanceRepository;

    @Value("${application.ai.gemini-api-key:}")
    private String geminiApiKey;

    private static final int WINDOW_DAYS = 14;
    private static final LocalTime LATE_SHIFT_TIME = LocalTime.of(18, 30);
    private static final double HEAVY_SHIFT_HOURS = 10.0;
    private static final String GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=";

    @Override
    @Transactional(readOnly = true)
    public List<OvertimeFatigueAlertDto> detectOvertimePatterns(boolean onlyFlagged) {
        LocalDate today = LocalDate.now();
        LocalDate windowStart = today.minusDays(WINDOW_DAYS - 1);

        List<User> activeUsers = new ArrayList<>();
        for (User u : userRepository.findAll()) {
            if (u.isActive() && u.getRole() == Role.EMPLOYEE) {
                activeUsers.add(u);
            }
        }

        // Pass 1: Collect 14-day attendance stats & compute team average OT (Anomaly Baseline)
        List<OvertimeFatigueAlertDto> analyzed = new ArrayList<>();
        double totalTeamOt = 0.0;

        for (User user : activeUsers) {
            OvertimeFatigueAlertDto dto = analyzeEmployee(user, windowStart, today);
            analyzed.add(dto);
            totalTeamOt += dto.getOvertimeHoursLast14Days();
        }

        double teamAvgOt = activeUsers.isEmpty()
                ? 0.0
                : Math.round((totalTeamOt / activeUsers.size()) * 100.0) / 100.0;

        // Pass 2: Apply Statistical Anomaly Boost (OT > 1.8x Team Average) & Fair Shift Rotation
        for (OvertimeFatigueAlertDto dto : analyzed) {
            dto.setTeamAverageOvertime(teamAvgOt);

            if (teamAvgOt > 0 && dto.getOvertimeHoursLast14Days() >= Math.max(8.0, teamAvgOt * 1.8)) {
                int boosted = Math.min(100, dto.getFatigueScore() + 15);
                dto.setFatigueScore(boosted);
                dto.getDetectedPatterns().add(
                        "Unbalanced OT load (" + dto.getOvertimeHoursLast14Days() + "h vs team avg " + teamAvgOt + "h)"
                );
                dto.setRiskLevel(classifyRisk(boosted));
            }
        }

        for (OvertimeFatigueAlertDto dto : analyzed) {
            if (!"LOW".equals(dto.getRiskLevel())) {
                OvertimeFatigueAlertDto relief = findFairestReliefStaff(dto, analyzed);
                if (relief != null) {
                    dto.setSuggestedReliefStaff(relief.getFullName() + " (" + relief.getOvertimeHoursLast14Days() + "h OT)");
                }
                dto.setRecommendation(buildBuiltInRecommendation(dto, relief));
            } else {
                dto.setRecommendation("Healthy workload balance. No fatigue alert triggered.");
            }
        }

        // Sort highest fatigue risk first
        analyzed.sort((a, b) -> {
            int cmp = Integer.compare(b.getFatigueScore(), a.getFatigueScore());
            if (cmp != 0) return cmp;
            return Double.compare(b.getOvertimeHoursLast14Days(), a.getOvertimeHoursLast14Days());
        });

        if (onlyFlagged) {
            List<OvertimeFatigueAlertDto> flagged = new ArrayList<>();
            for (OvertimeFatigueAlertDto item : analyzed) {
                if (!"LOW".equals(item.getRiskLevel())) {
                    flagged.add(item);
                }
            }
            return flagged;
        }

        return analyzed;
    }

    @Override
    @Transactional(readOnly = true)
    public AiWellbeingAdviceDto generateWellbeingAdvice() {
        List<OvertimeFatigueAlertDto> allPatterns = detectOvertimePatterns(false);
        List<OvertimeFatigueAlertDto> flagged = new ArrayList<>();
        for (OvertimeFatigueAlertDto dto : allPatterns) {
            if (!"LOW".equals(dto.getRiskLevel())) {
                flagged.add(dto);
            }
        }

        double teamAvg = allPatterns.isEmpty() ? 0.0 : allPatterns.get(0).getTeamAverageOvertime();

        // Generate shift and well-being plan using Gemini Generative AI if an API key is configured
        if (geminiApiKey != null && !geminiApiKey.trim().isEmpty()) {
            String geminiText = callGeminiApi(allPatterns, flagged, teamAvg);
            if (geminiText != null && !geminiText.isBlank()) {
                return AiWellbeingAdviceDto.builder()
                        .source("GEMINI_AI")
                        .flaggedStaffCount(flagged.size())
                        .teamAverageOtHours(teamAvg)
                        .advice(geminiText.trim())
                        .build();
            }
        }

        // Use built-in AI summary fallback when no API key is set or when offline
        return AiWellbeingAdviceDto.builder()
                .source("BUILT_IN_AI")
                .flaggedStaffCount(flagged.size())
                .teamAverageOtHours(teamAvg)
                .advice(buildFallbackSummary(flagged, allPatterns, teamAvg))
                .build();
    }

    private OvertimeFatigueAlertDto analyzeEmployee(User user, LocalDate windowStart, LocalDate today) {
        List<Attendance> records = attendanceRepository
                .findByUserIdAndDateBetweenOrderByDateDesc(user.getId(), windowStart, today);

        Map<LocalDate, Attendance> dateMap = new HashMap<>();
        double totalOt = 0.0;
        int lateShifts = 0;

        for (Attendance a : records) {
            dateMap.put(a.getDate(), a);
            if (a.getOvertimeHours() != null && a.getOvertimeHours() > 0) {
                totalOt += a.getOvertimeHours();
            }
            if (isLateOrHeavyShift(a)) {
                lateShifts++;
            }
        }
        totalOt = Math.round(totalOt * 100.0) / 100.0;

        // 1. Consecutive Working Days
        LocalDate workCursor = dateMap.containsKey(today) ? today : today.minusDays(1);
        int consecutiveWorkDays = 0;
        while (!workCursor.isBefore(windowStart)) {
            Attendance a = dateMap.get(workCursor);
            if (a != null && isWorkedDay(a)) {
                consecutiveWorkDays++;
                workCursor = workCursor.minusDays(1);
            } else {
                break;
            }
        }

        // 2. Consecutive Overtime / Late Shifts
        Attendance todayAtt = dateMap.get(today);
        LocalDate otCursor = (todayAtt != null && todayAtt.getCheckOutTime() != null) ? today : today.minusDays(1);
        int consecutiveOtDays = 0;
        while (!otCursor.isBefore(windowStart)) {
            Attendance a = dateMap.get(otCursor);
            if (a != null && isOvertimeOrLateShift(a)) {
                consecutiveOtDays++;
                otCursor = otCursor.minusDays(1);
            } else {
                break;
            }
        }

        // 3. Heuristic Risk Score (0 - 100)
        int score = 0;
        List<String> patterns = new ArrayList<>();

        if (consecutiveOtDays >= 5) {
            score += 40;
            patterns.add(consecutiveOtDays + " consecutive OT / late shifts");
        } else if (consecutiveOtDays >= 3) {
            score += 25;
            patterns.add(consecutiveOtDays + " consecutive OT / late shifts");
        } else if (consecutiveOtDays == 2) {
            score += 10;
        }

        if (totalOt >= 20.0) {
            score += 30;
            patterns.add("High 14-day overtime (" + totalOt + " hrs)");
        } else if (totalOt >= 12.0) {
            score += 20;
            patterns.add("Elevated 14-day overtime (" + totalOt + " hrs)");
        } else if (totalOt >= 6.0) {
            score += 10;
        }

        if (consecutiveWorkDays >= 10) {
            score += 25;
            patterns.add("Worked " + consecutiveWorkDays + " days straight without off-day");
        } else if (consecutiveWorkDays >= 7) {
            score += 15;
            patterns.add("Worked " + consecutiveWorkDays + " consecutive days");
        }

        if (lateShifts >= 3) {
            score += 15;
            patterns.add(lateShifts + " heavy/late shifts in 14 days");
        } else if (lateShifts >= 1) {
            score += 5;
        }

        score = Math.min(100, score);

        return OvertimeFatigueAlertDto.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .username(user.getUsername())
                .designation(user.getDesignation() != null ? user.getDesignation().name() : "")
                .fatigueScore(score)
                .riskLevel(classifyRisk(score))
                .consecutiveOvertimeDays(consecutiveOtDays)
                .consecutiveWorkDays(consecutiveWorkDays)
                .lateShiftCount(lateShifts)
                .overtimeHoursLast14Days(totalOt)
                .detectedPatterns(patterns)
                .build();
    }

    private String callGeminiApi(List<OvertimeFatigueAlertDto> allStaff, List<OvertimeFatigueAlertDto> flagged, double teamAvg) {
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("You are an HR Well-being AI Assistant for Mega Supply (PVT) LTD hardware store in Sri Lanka. ");
            prompt.append("Analyze the following 14-day staff overtime data and give a short, practical 3-bullet action plan for the Shop Owner ");
            prompt.append("to prevent employee burnout and keep shift distribution fair. Keep response concise (under 110 words), plain text bullets only.\n\n");
            prompt.append("Team 14-Day Average OT: ").append(teamAvg).append(" hrs\n");

            for (OvertimeFatigueAlertDto s : allStaff) {
                prompt.append("- ").append(s.getFullName())
                        .append(" (").append(s.getDesignation()).append("): ")
                        .append("Risk=").append(s.getRiskLevel())
                        .append(" (").append(s.getFatigueScore()).append("/100), ")
                        .append("OT Streak=").append(s.getConsecutiveOvertimeDays()).append("d, ")
                        .append("14d OT=").append(s.getOvertimeHoursLast14Days()).append("h, ")
                        .append("Work Streak=").append(s.getConsecutiveWorkDays()).append("d\n");
            }

            if (flagged.isEmpty()) {
                prompt.append("\nNo staff are currently flagged at high/medium fatigue risk. Confirm healthy balance and give 2 brief proactive tips.");
            }

            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> body = Map.of(
                    "contents", List.of(
                            Map.of(
                                    "role", "user",
                                    "parts", List.of(Map.of("text", prompt.toString()))
                            )
                    )
            );

            String trimmedKey = geminiApiKey.trim();
            String endpoint = trimmedKey.startsWith("AQ.")
                    ? "https://aiplatform.googleapis.com/v1/publishers/google/models/gemini-2.5-flash:generateContent?key="
                    : GEMINI_ENDPOINT;

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint + trimmedKey))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                JsonNode root = mapper.readTree(response.body());
                return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
            }
            return null;
        } catch (Exception e) {
            return null; // Graceful fallback to Built-in AI
        }
    }

    private String buildFallbackSummary(List<OvertimeFatigueAlertDto> flagged, List<OvertimeFatigueAlertDto> all, double teamAvg) {
        if (flagged.isEmpty()) {
            return "• All " + all.size() + " active staff members are currently within healthy overtime limits (Team 14-day avg: " + teamAvg + " hrs).\n" +
                    "• Continue rotating late shifts evenly across technicians and sales staff.\n" +
                    "• Remind permanent staff to utilize their 5 Monthly Paid Off-Days to maintain energy and productivity.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("• Burnout Prevention: ").append(flagged.size())
                .append(" staff member(s) flagged above safe overtime thresholds (Team 14-day avg: ").append(teamAvg).append(" hrs).\n");

        OvertimeFatigueAlertDto top = flagged.get(0);
        sb.append("• Priority Action: Grant ").append(top.getFullName())
                .append(" (Score ").append(top.getFatigueScore()).append("/100, ")
                .append(top.getConsecutiveOvertimeDays()).append("-day OT streak) a Monthly Off-Day or standard shift tomorrow.\n");

        if (top.getSuggestedReliefStaff() != null) {
            sb.append("• Fair Shift Rotation: Reassign upcoming late/OT shifts to ").append(top.getSuggestedReliefStaff())
                    .append(" to keep workload distribution fair across the store.");
        } else {
            sb.append("• Fair Shift Rotation: Cap consecutive late shifts to a maximum of 2 days per employee this week.");
        }
        return sb.toString();
    }

    private OvertimeFatigueAlertDto findFairestReliefStaff(OvertimeFatigueAlertDto tired, List<OvertimeFatigueAlertDto> all) {
        OvertimeFatigueAlertDto sameRole = null;
        OvertimeFatigueAlertDto anyRole = null;

        for (OvertimeFatigueAlertDto c : all) {
            if (c.getUserId().equals(tired.getUserId())) continue;
            if (!"LOW".equals(c.getRiskLevel())) continue;

            if (c.getDesignation().equals(tired.getDesignation())) {
                if (sameRole == null || c.getOvertimeHoursLast14Days() < sameRole.getOvertimeHoursLast14Days()) {
                    sameRole = c;
                }
            }
            if (anyRole == null || c.getOvertimeHoursLast14Days() < anyRole.getOvertimeHoursLast14Days()) {
                anyRole = c;
            }
        }
        return sameRole != null ? sameRole : anyRole;
    }

    private String buildBuiltInRecommendation(OvertimeFatigueAlertDto dto, OvertimeFatigueAlertDto relief) {
        String base = "HIGH".equals(dto.getRiskLevel())
                ? "High burnout risk! Schedule a Monthly Off-Day soon and avoid assigning more late shifts."
                : "Early fatigue pattern detected. Avoid consecutive overtime shifts over the next few days.";

        if (relief != null) {
            return base + " Consider rotating late shifts to " + relief.getFullName()
                    + " (only " + relief.getOvertimeHoursLast14Days() + " hrs OT in 14 days).";
        }
        return base;
    }

    private String classifyRisk(int score) {
        if (score >= 60) return "HIGH";
        if (score >= 30) return "MEDIUM";
        return "LOW";
    }

    private boolean isWorkedDay(Attendance a) {
        return a.getStatus() == AttendanceStatus.ON_TIME
                || a.getStatus() == AttendanceStatus.LATE
                || a.getStatus() == AttendanceStatus.HALF_DAY;
    }

    private boolean isOvertimeOrLateShift(Attendance a) {
        boolean hasOt = a.getOvertimeHours() != null && a.getOvertimeHours() > 0;
        boolean stayedLate = a.getCheckOutTime() != null && !a.getCheckOutTime().isBefore(LATE_SHIFT_TIME);
        return hasOt || stayedLate;
    }

    private boolean isLateOrHeavyShift(Attendance a) {
        boolean longHrs = a.getWorkingHours() != null && a.getWorkingHours() >= HEAVY_SHIFT_HOURS;
        boolean lateOut = a.getCheckOutTime() != null && !a.getCheckOutTime().isBefore(LATE_SHIFT_TIME);
        return longHrs || lateOut;
    }
}