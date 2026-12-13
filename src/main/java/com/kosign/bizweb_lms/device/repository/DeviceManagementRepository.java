package com.kosign.bizweb_lms.device.repository;

import com.kosign.bizweb_lms.device.model.DeviceSession;
import com.kosign.bizweb_lms.device.model.DeviceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface DeviceManagementRepository extends JpaRepository<DeviceSession, Long> {

    DeviceSession findByDeviceId(String deviceId);
    
    // Method to find all device sessions by device ID (handles multiple users on same device)
    List<DeviceSession> findAllByDeviceId(String deviceId);
    
    // Method to find device session(s) by device ID and user ID (list to avoid non-unique result when duplicates exist)
    List<DeviceSession> findAllByDeviceIdAndUserId(String deviceId, Long userId);

    // Method to find all device sessions by user ID
    List<DeviceSession> findAllByUserId(Long userId);

    // Method to delete a device session by device token
//    void deleteByDeviceToken(String deviceToken);

    // Method to count the number of devices registered by a user
    long countByUserId(Long userId);

    // Method to find all device sessions by status
    List<DeviceSession> findAllByStatus(DeviceStatus status);

    boolean existsByUserIdAndStatus(Long userId, DeviceStatus status);


    void deleteAllByUserId(Long userId);

    @Modifying
    @Transactional
    @Query("DELETE FROM DeviceSession d WHERE d.userId = :userId AND d.id <> :keepId")
    void deleteAllByUserIdAndIdNot(@Param("userId") Long userId, @Param("keepId") Long keepId);

    @Modifying
    @Transactional
    @Query("DELETE FROM DeviceSession d WHERE d.userId = :userId AND (d.status = :status OR d.status IS NULL)")
    void deleteAllByUserIdAndStatusOrNull(@Param("userId") Long userId, @Param("status") DeviceStatus status);

    @Modifying
    @Transactional
    @Query("DELETE FROM DeviceSession d WHERE d.deviceId IN :deviceIds")
    void deleteAllByDeviceIdIn(List<String> deviceIds);

    // ---- Company-scoped lookups (DeviceSession only has userId; the company comes from the user) ----

    @Query("SELECT d FROM DeviceSession d WHERE d.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    List<DeviceSession> findAllByOrganizationId(@Param("orgId") String orgId);

    @Query("SELECT d FROM DeviceSession d WHERE d.status = :status AND d.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    List<DeviceSession> findAllByStatusAndOrganizationId(@Param("status") DeviceStatus status, @Param("orgId") String orgId);

    @Query("SELECT COUNT(d) FROM DeviceSession d WHERE d.status = :status AND d.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    long countByStatusAndOrganizationId(@Param("status") DeviceStatus status, @Param("orgId") String orgId);

    @Query("SELECT d FROM DeviceSession d WHERE d.deviceId = :deviceId AND d.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    List<DeviceSession> findAllByDeviceIdAndOrganizationId(@Param("deviceId") String deviceId, @Param("orgId") String orgId);

    @Modifying
    @Transactional
    @Query("DELETE FROM DeviceSession d WHERE d.deviceId IN :deviceIds AND d.userId IN (SELECT u.id FROM User u WHERE u.organization.id = :orgId)")
    void deleteAllByDeviceIdInAndOrganizationId(@Param("deviceIds") List<String> deviceIds, @Param("orgId") String orgId);
}
