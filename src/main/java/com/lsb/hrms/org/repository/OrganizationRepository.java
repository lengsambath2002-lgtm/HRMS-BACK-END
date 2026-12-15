package com.lsb.hrms.org.repository;

import com.lsb.hrms.org.model.Organization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;


@Repository
public interface OrganizationRepository extends JpaRepository<Organization, String> {
    Organization getOrganizationById(String id);

    java.util.Optional<Organization> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    java.util.List<Organization> findByStatusOrderByCreatedAtDesc(String status);

    java.util.List<Organization> findAllByOrderByCreatedAtDesc();

    /** Platform company list: optional status (ACTIVE also matches no status) and a name/code/email search. */
    @Query("""
            select o from Organization o
            where (:status is null
                   or (:status = 'ACTIVE' and (o.status is null or o.status = 'ACTIVE'))
                   or o.status = :status)
              and (:q is null
                   or lower(o.name) like :q escape '\\' or lower(o.code) like :q escape '\\'
                   or lower(coalesce(o.contactEmail, '')) like :q escape '\\')
            order by o.createdAt desc, o.id
            """)
    org.springframework.data.domain.Page<Organization> search(@org.springframework.data.repository.query.Param("status") String status,
                                                             @org.springframework.data.repository.query.Param("q") String q,
                                                             org.springframework.data.domain.Pageable pageable);

    /** Another company already using this tax ID (case-insensitive). */
    boolean existsByTaxIdIgnoreCaseAndIdNot(String taxId, String id);

    long countByCreatedAtGreaterThanEqual(java.time.LocalDateTime since);

    java.util.List<Organization> findByCreatedAtGreaterThanEqual(java.time.LocalDateTime since);
}
