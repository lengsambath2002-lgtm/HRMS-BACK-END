package com.kosign.bizweb_lms.notification.repository;

import com.kosign.bizweb_lms.notification.model.Announcement;
import com.kosign.bizweb_lms.org.model.Organization;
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
    
    Page<Announcement> findByOrganizationOrderByIsPinnedDescCreatedAtDesc(Organization organization, Pageable pageable);
    
    List<Announcement> findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(Organization organization);
    
    Page<Announcement> findByOrganizationAndIsActiveTrueOrderByIsPinnedDescCreatedAtDesc(Organization organization, Pageable pageable);
    
    Optional<Announcement> findByIdAndOrganization(Long id, Organization organization);
    
    @Query("SELECT a FROM Announcement a WHERE a.organization = :organization AND a.isActive = true ORDER BY a.isPinned DESC, a.createdAt DESC")
    List<Announcement> findActiveAnnouncementsByOrganization(@Param("organization") Organization organization);
}


