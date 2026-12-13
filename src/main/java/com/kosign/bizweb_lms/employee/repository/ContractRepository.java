package com.kosign.bizweb_lms.employee.repository;

import com.kosign.bizweb_lms.employee.model.Contract;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Contracts are per company. */
@Repository
public interface ContractRepository extends JpaRepository<Contract, Long> {
    List<Contract> findByOrgIdOrderByIdAsc(String orgId);
    Optional<Contract> findByIdAndOrgId(Long id, String orgId);
    List<Contract> findByOrgIdIsNull();
}
