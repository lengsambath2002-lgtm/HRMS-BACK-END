package com.kosign.bizweb_lms.repository.org;

import com.kosign.bizweb_lms.model.org.OrgChangeLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrgChangeLogRepository extends JpaRepository<OrgChangeLog, Long> {
    List<OrgChangeLog> findByOrgIdOrderByCreatedAtDescIdDesc(String orgId, Pageable page);

    /** Organization changes only (other areas, e.g. the calendar, are left out). */
    List<OrgChangeLog> findByOrgIdAndEntityTypeNotOrderByCreatedAtDescIdDesc(String orgId, String excludedType, Pageable page);
    List<OrgChangeLog> findByOrgIdAndEntityTypeAndEntityIdOrderByCreatedAtDescIdDesc(String orgId, String entityType, Long entityId);
}
