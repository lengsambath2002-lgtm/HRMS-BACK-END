package com.kosign.bizweb_lms.notification.repository;

import com.kosign.bizweb_lms.notification.model.NotificationModel;
import com.kosign.bizweb_lms.notification.model.UserNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
@Repository
public interface NotificationRepository extends JpaRepository<NotificationModel,Long> {
    Optional<NotificationModel> findByDeviceToken(String deviceToken);
    List<NotificationModel> findByUserId(Long user);

    @Query("SELECT nm FROM NotificationModel nm WHERE nm.userId IN :userIds")
    List<NotificationModel> findByUserIdIn(@Param("userIds") Collection<Long> userIds);

    /** FCM tokens registered by users of the given company. */
    @Query("SELECT nm FROM NotificationModel nm WHERE nm.deviceToken IN :tokens AND nm.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    List<NotificationModel> findByDeviceTokenInAndOrganizationId(@Param("tokens") Collection<String> tokens, @Param("orgId") String orgId);
}
