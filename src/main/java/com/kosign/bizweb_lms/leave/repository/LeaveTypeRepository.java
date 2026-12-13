package com.kosign.bizweb_lms.leave.repository;

import com.kosign.bizweb_lms.leave.model.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveTypeRepository extends JpaRepository<LeaveType, String> {
    /**
     * Find a leave type by its ID
     *
     * @param id The leave type ID
     * @return Optional containing the leave type if found
     */
    Optional<LeaveType> findById(String id);

}
