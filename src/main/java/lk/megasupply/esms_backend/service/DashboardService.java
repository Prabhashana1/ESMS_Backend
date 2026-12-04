package lk.megasupply.esms_backend.service;

import lk.megasupply.esms_backend.dto.EmployeeDashboardDto;
import lk.megasupply.esms_backend.dto.OwnerDashboardDto;

public interface DashboardService {

    OwnerDashboardDto getOwnerDashboard();

    EmployeeDashboardDto getEmployeeDashboard(String username);
}