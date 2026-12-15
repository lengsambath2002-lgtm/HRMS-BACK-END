package com.lsb.hrms.notification.repository;

import com.lsb.hrms.notification.model.NotificationModel;
import com.lsb.hrms.notification.model.UserNotification;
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

}
