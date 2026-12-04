package lk.megasupply.esms_backend.controller;

import lk.megasupply.esms_backend.dto.EmployeeDashboardDto;
import lk.megasupply.esms_backend.dto.OwnerDashboardDto;
import lk.megasupply.esms_backend.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/owner")
    @PreAuthorize("hasRole('OWNER')")
    public ResponseEntity<OwnerDashboardDto> getOwnerDashboard() {
        return ResponseEntity.ok(dashboardService.getOwnerDashboard());
    }

    @GetMapping("/employee")
    @PreAuthorize("hasAnyRole('OWNER', 'EMPLOYEE')")
    public ResponseEntity<EmployeeDashboardDto> getEmployeeDashboard(Authentication authentication) {
        return ResponseEntity.ok(dashboardService.getEmployeeDashboard(authentication.getName()));
    }
}