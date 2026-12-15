package com.lsb.hrms.notification.repository;

import com.lsb.hrms.notification.model.Announcement;
import com.lsb.hrms.org.model.Organization;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {
    
    List<Announcement> findByOrganizationOrderByIsPinnedDescCreatedAtDesc(Organization organization);
    
    List<Announcement> findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(Organization organization);
    
    Optional<Announcement> findByIdAndOrganization(Long id, Organization organization);
    
    @Query("SELECT a FROM Announcement a WHERE a.organization = :organization AND a.isActive = true ORDER BY a.isPinned DESC, a.createdAt DESC")
    List<Announcement> findActiveAnnouncementsByOrganization(@Param("organization") Organization organization);
}


