package lk.megasupply.esms_backend.repository;

import lk.megasupply.esms_backend.entity.LeaveRequest;
import lk.megasupply.esms_backend.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    // සේවකයාගේ තමන්ගේ Leave Requests (අලුත්ම ඒවා මුලින්)
    List<LeaveRequest> findByUserUsernameOrderByRequestedAtDesc(String username);

    // Owner ට සියලුම Leave Requests බැලීමට
    List<LeaveRequest> findAllByOrderByRequestedAtDesc();

    // Status අනුව Filter කිරීම (PENDING, APPROVED, REJECTED)
    List<LeaveRequest> findByStatusOrderByRequestedAtDesc(RequestStatus status);

    // වසරක Leave Balance ගණනය කිරීමට අදාළ සේවකයාගේ වසරේ ඉල්ලීම් ගැනීම
    List<LeaveRequest> findByUserIdAndStartDateBetween(Long userId, LocalDate yearStart, LocalDate yearEnd);

    // එකම දිනවලට Overlap වන Pending හෝ Approved Leave තිබේදැයි පරීක්ෂා කිරීම
    @Query("SELECT CASE WHEN COUNT(l) > 0 THEN true ELSE false END FROM LeaveRequest l " +
            "WHERE l.user.id = :userId AND l.status IN :statuses " +
            "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    boolean existsOverlappingLeave(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") List<RequestStatus> statuses
    );

    // Payroll ගණනයේදී අදාළ මාසය තුළ Approved වූ නිවාඩු ලබාගැනීමට
    @Query("SELECT l FROM LeaveRequest l WHERE l.user.id = :userId AND l.status = :status " +
            "AND l.startDate <= :monthEnd AND l.endDate >= :monthStart")
    List<LeaveRequest> findApprovedLeavesInMonth(
            @Param("userId") Long userId,
            @Param("status") RequestStatus status,
            @Param("monthStart") LocalDate monthStart,
            @Param("monthEnd") LocalDate monthEnd
    );
}