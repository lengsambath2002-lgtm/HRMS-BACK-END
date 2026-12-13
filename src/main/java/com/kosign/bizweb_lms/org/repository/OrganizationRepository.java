package com.kosign.bizweb_lms.org.repository;

import com.kosign.bizweb_lms.org.model.Organization;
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
}
