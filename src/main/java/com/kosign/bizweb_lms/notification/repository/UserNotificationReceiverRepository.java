package com.kosign.bizweb_lms.notification.repository;

import com.kosign.bizweb_lms.notification.model.UserNotificationReceiver;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserNotificationReceiverRepository extends JpaRepository<UserNotificationReceiver, Long> {

    @Query("""
        select u from UserNotificationReceiver u where u.notification.notificationId = :notificationId
""")
    List<UserNotificationReceiver> getAllByNotificationId(Long notificationId);


    @Query(value = """
SELECT r.*
FROM user_notification_receivers r
JOIN user_notification n ON r.notification_id = n.notification_id
WHERE r.receiver_id = :receiverId AND n.notification_id = :notificationId
""", nativeQuery = true)
    List<UserNotificationReceiver> getAllByNotificationId_AndReceiver(Long notificationId,Long receiverId);
    @Query(value = """
SELECT r.* FROM user_notification n
JOIN user_notification_receivers r ON n.notification_id = r.notification_id
WHERE r.receiver_id = :receiverId
AND n.status IN ('ACCEPTED', 'REJECTED')
AND (n.type IN ('ANNUAL_LEAVE', 'SICK_LEAVE', 'MATERNITY_LEAVE', 'WORK_RELATED_LEAVE', 'SPECIAL_LEAVE')
     OR n.type IN ('WEEK_DAY', 'WEEKEND', 'HOLIDAY'))
ORDER BY n.created_date DESC
""", nativeQuery = true)
    List<UserNotificationReceiver> getAllNotificationsByReceiverId(@Param("receiverId") Long receiverId, Pageable pageable);

    @Query(value = """
SELECT r.* FROM user_notification n
JOIN user_notification_receivers r ON n.notification_id = r.notification_id
WHERE r.receiver_id = :receiverId
AND n.status IN ('ACCEPTED', 'REJECTED')
AND (n.type IN ('ANNUAL_LEAVE', 'SICK_LEAVE', 'MATERNITY_LEAVE', 'WORK_RELATED_LEAVE', 'SPECIAL_LEAVE')
     OR n.type IN ('WEEK_DAY', 'WEEKEND', 'HOLIDAY'))
ORDER BY n.created_date DESC
""", nativeQuery = true)
    List<UserNotificationReceiver> getAllNotificationsByReceiverIdWithoutPagination(@Param("receiverId") Long receiverId);

    /**
     * Gets ALL UserNotificationReceiver records for a receiver without any status or type filters.
     * Used for marking all notifications as read.
     * Uses Spring Data JPA method naming: receiver is a relationship, so we use receiver.id
     */
    List<UserNotificationReceiver> findByReceiver_Id(Long receiverId);

    @Query(value = """
SELECT COUNT(r.id) FROM user_notification n
JOIN user_notification_receivers r ON n.notification_id = r.notification_id
WHERE r.receiver_id = :receiverId
AND n.status IN ('ACCEPTED', 'REJECTED')
AND (n.type IN ('ANNUAL_LEAVE', 'SICK_LEAVE', 'MATERNITY_LEAVE', 'WORK_RELATED_LEAVE', 'SPECIAL_LEAVE')
     OR n.type IN ('WEEK_DAY', 'WEEKEND', 'HOLIDAY'))
AND r.is_read = true
""", nativeQuery = true)
    long countReadByReceiverId(@Param("receiverId") Long receiverId);

    @Query(value = """
SELECT COUNT(r.id) FROM user_notification n
JOIN user_notification_receivers r ON n.notification_id = r.notification_id
WHERE r.receiver_id = :receiverId
AND n.status IN ('ACCEPTED', 'REJECTED')
AND (n.type IN ('ANNUAL_LEAVE', 'SICK_LEAVE', 'MATERNITY_LEAVE', 'WORK_RELATED_LEAVE', 'SPECIAL_LEAVE')
     OR n.type IN ('WEEK_DAY', 'WEEKEND', 'HOLIDAY'))
AND (r.is_read = false OR r.is_read IS NULL)
""", nativeQuery = true)
    long countUnreadByReceiverId(@Param("receiverId") Long receiverId);

}
