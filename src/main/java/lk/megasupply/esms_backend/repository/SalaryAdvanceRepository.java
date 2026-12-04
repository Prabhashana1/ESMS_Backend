package lk.megasupply.esms_backend.repository;

import lk.megasupply.esms_backend.entity.SalaryAdvance;
import lk.megasupply.esms_backend.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SalaryAdvanceRepository extends JpaRepository<SalaryAdvance, Long> {

    // සේවකයාගේ තමන්ගේ Advances (අලුත්ම ඒවා මුලින්)
    List<SalaryAdvance> findByUserUsernameOrderByCreatedAtDesc(String username);

    // Owner ට සියලුම Advances බැලීමට
    List<SalaryAdvance> findAllByOrderByCreatedAtDesc();

    // Status අනුව Filter කිරීම
    List<SalaryAdvance> findByStatusOrderByCreatedAtDesc(RequestStatus status);

    // නිශ්චිත මාසයක සේවකයාගේ Advance Limit ගණනය කිරීමට
    List<SalaryAdvance> findByUserIdAndDeductionYearAndDeductionMonth(Long userId, int deductionYear, int deductionMonth);

    // Payroll ගණනයේදී අදාළ මාසයේ APPROVED Advances පමණක් ගැනීමට
    List<SalaryAdvance> findByUserIdAndDeductionYearAndDeductionMonthAndStatus(
            Long userId, int deductionYear, int deductionMonth, RequestStatus status
    );
}