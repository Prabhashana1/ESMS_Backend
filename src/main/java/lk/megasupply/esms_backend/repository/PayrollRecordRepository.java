package lk.megasupply.esms_backend.repository;

import lk.megasupply.esms_backend.entity.PayrollRecord;
import lk.megasupply.esms_backend.enums.PayrollStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PayrollRecordRepository extends JpaRepository<PayrollRecord, Long> {

    Optional<PayrollRecord> findByUserIdAndPayrollYearAndPayrollMonth(Long userId, int payrollYear, int payrollMonth);

    // Get all payroll records for a given month (Owner)
    List<PayrollRecord> findByPayrollYearAndPayrollMonthOrderByUserFullNameAsc(int payrollYear, int payrollMonth);

    // Filter payroll records by month and status (Owner)
    List<PayrollRecord> findByPayrollYearAndPayrollMonthAndStatusOrderByUserFullNameAsc(
            int payrollYear, int payrollMonth, PayrollStatus status
    );

    // Get only CONFIRMED and PAID payslips for an employee
    List<PayrollRecord> findByUserUsernameAndStatusInOrderByPayrollYearDescPayrollMonthDesc(
            String username, List<PayrollStatus> statuses
    );
}