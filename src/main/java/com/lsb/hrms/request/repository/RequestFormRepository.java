package com.lsb.hrms.request.repository;

import com.lsb.hrms.request.model.RequestForm;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RequestFormRepository extends JpaRepository<RequestForm, Long> {

    List<RequestForm> findByOrgIdOrderBySortOrderAscIdAsc(String orgId);

    Optional<RequestForm> findByIdAndOrgId(Long id, String orgId);

    boolean existsByOrgIdAndKindAndIdNot(String orgId, String kind, Long id);

    boolean existsByOrgIdAndKind(String orgId, String kind);
}
