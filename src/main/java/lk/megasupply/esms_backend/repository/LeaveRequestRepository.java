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

    // Get an employee's own leave requests (newest first)
    List<LeaveRequest> findByUserUsernameOrderByRequestedAtDesc(String username);

    // Get all leave requests (Owner)
    List<LeaveRequest> findAllByOrderByRequestedAtDesc();

    // Filter leave requests by status (PENDING, APPROVED, REJECTED)
    List<LeaveRequest> findByStatusOrderByRequestedAtDesc(RequestStatus status);

    // Get an employee's leave requests for a year to calculate leave balance
    List<LeaveRequest> findByUserIdAndStartDateBetween(Long userId, LocalDate yearStart, LocalDate yearEnd);

    // Check if there is an overlapping PENDING or APPROVED leave for the date range
    @Query("SELECT CASE WHEN COUNT(l) > 0 THEN true ELSE false END FROM LeaveRequest l " +
            "WHERE l.user.id = :userId AND l.status IN :statuses " +
            "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    boolean existsOverlappingLeave(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("statuses") List<RequestStatus> statuses
    );

    // Get approved leaves overlapping a month for payroll calculation
    @Query("SELECT l FROM LeaveRequest l WHERE l.user.id = :userId AND l.status = :status " +
            "AND l.startDate <= :monthEnd AND l.endDate >= :monthStart")
    List<LeaveRequest> findApprovedLeavesInMonth(
            @Param("userId") Long userId,
            @Param("status") RequestStatus status,
            @Param("monthStart") LocalDate monthStart,
            @Param("monthEnd") LocalDate monthEnd
    );
}