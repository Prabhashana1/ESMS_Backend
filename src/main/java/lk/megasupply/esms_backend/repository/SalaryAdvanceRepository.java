package lk.megasupply.esms_backend.repository;

import lk.megasupply.esms_backend.entity.SalaryAdvance;
import lk.megasupply.esms_backend.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SalaryAdvanceRepository extends JpaRepository<SalaryAdvance, Long> {

    // Get an employee's own salary advances (newest first)
    List<SalaryAdvance> findByUserUsernameOrderByCreatedAtDesc(String username);

    // Get all salary advances (Owner)
    List<SalaryAdvance> findAllByOrderByCreatedAtDesc();

    // Filter salary advances by status
    List<SalaryAdvance> findByStatusOrderByCreatedAtDesc(RequestStatus status);

    // Get an employee's advances for a specific month to calculate the advance limit
    List<SalaryAdvance> findByUserIdAndDeductionYearAndDeductionMonth(Long userId, int deductionYear, int deductionMonth);

    // Get only APPROVED advances for a specific month for payroll calculation
    List<SalaryAdvance> findByUserIdAndDeductionYearAndDeductionMonthAndStatus(
            Long userId, int deductionYear, int deductionMonth, RequestStatus status
    );
}