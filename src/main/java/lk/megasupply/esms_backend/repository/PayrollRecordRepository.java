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

    // Owner ට මාසය අනුව Payroll ලැයිස්තුව ගැනීමට
    List<PayrollRecord> findByPayrollYearAndPayrollMonthOrderByUserFullNameAsc(int payrollYear, int payrollMonth);

    // Owner ට මාසය + Status අනුව Filter කිරීමට
    List<PayrollRecord> findByPayrollYearAndPayrollMonthAndStatusOrderByUserFullNameAsc(
            int payrollYear, int payrollMonth, PayrollStatus status
    );

    // Employee ට තමන්ගේ CONFIRMED & PAID Payslips පමණක් ගැනීමට
    List<PayrollRecord> findByUserUsernameAndStatusInOrderByPayrollYearDescPayrollMonthDesc(
            String username, List<PayrollStatus> statuses
    );
}