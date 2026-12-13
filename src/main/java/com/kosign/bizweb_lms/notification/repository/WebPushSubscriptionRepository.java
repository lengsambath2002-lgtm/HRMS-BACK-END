package com.kosign.bizweb_lms.notification.repository;

import com.kosign.bizweb_lms.notification.model.WebPushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WebPushSubscriptionRepository extends JpaRepository<WebPushSubscription, Long> {
    Optional<WebPushSubscription> findByEndpoint(String endpoint);
    List<WebPushSubscription> findByUserId(Long userId);
    
    @Modifying
    @Query("DELETE FROM WebPushSubscription w WHERE w.endpoint = :endpoint")
    void deleteByEndpoint(@Param("endpoint") String endpoint);

    /** Subscriptions of users of the given company. */
    @Query("SELECT w FROM WebPushSubscription w WHERE w.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    List<WebPushSubscription> findAllByOrganizationId(@Param("orgId") String orgId);
}

