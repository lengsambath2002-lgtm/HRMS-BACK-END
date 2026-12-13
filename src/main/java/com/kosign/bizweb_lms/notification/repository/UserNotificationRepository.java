package com.kosign.bizweb_lms.notification.repository;

import com.kosign.bizweb_lms.notification.model.UserNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {
    List<UserNotification> getAllNotificationsBySenderId(@Param("userId") Long userId);

    @Query("SELECT un FROM user_notification un WHERE un.sender.department.id = :departmentId")
    List<UserNotification> getAllNotificationsByDepartment(@Param("departmentId") Long departmentId);

    @Query("SELECT un FROM user_notification un WHERE un.sender.department.name = :departmentName AND un.sender.id <> :userId AND un.status ='REQUEST' ")
    List<UserNotification> getLeaveNotificationsByDepartmentExcludingUserAndStatus(@Param("departmentName") String departmentName, @Param("userId") Long userId);

    @Query("SELECT un FROM user_notification un WHERE un.sender.department.name IN :departmentNames AND un.sender.id <> :userId AND un.status ='REQUEST' ")
    List<UserNotification> getLeaveNotificationsByDepartmentsExcludingUserAndStatus(@Param("departmentNames") List<String> departmentNames, @Param("userId") Long userId);

    List<UserNotification> getAllNotificationsByNotificationId(Long notificationId);

    @Query(value = """
  SELECT n.*,r.is_read FROM user_notification n
  JOIN user_notification_receivers r ON n.notification_id = r.notification_id
  WHERE r.receiver_id = :receiverId ORDER BY n.created_date DESC
""", nativeQuery = true)
    List<UserNotification> getAllNotificationsByReceiverId(@Param("receiverId") Long receiverId);

    // ---- Company-scoped (department names repeat across companies, so also filter on the sender's company) ----

    @Query("SELECT un FROM user_notification un WHERE un.sender.department.name = :departmentName AND un.sender.organization.id = :orgId AND un.sender.id <> :userId AND un.status ='REQUEST' ")
    List<UserNotification> getLeaveNotificationsByDepartmentExcludingUserAndStatusInOrganization(@Param("departmentName") String departmentName, @Param("userId") Long userId, @Param("orgId") String orgId);

    @Query("SELECT un FROM user_notification un WHERE un.sender.department.name IN :departmentNames AND un.sender.organization.id = :orgId AND un.sender.id <> :userId AND un.status ='REQUEST' ")
    List<UserNotification> getLeaveNotificationsByDepartmentsExcludingUserAndStatusInOrganization(@Param("departmentNames") List<String> departmentNames, @Param("userId") Long userId, @Param("orgId") String orgId);

}
