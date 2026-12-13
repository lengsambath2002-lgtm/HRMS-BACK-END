package com.kosign.bizweb_lms.attendance.repository;

import com.kosign.bizweb_lms.attendance.dto.AttendanceDailySummaryDtoInjection;
import com.kosign.bizweb_lms.attendance.dto.AttendanceLedgerProjection;
import com.kosign.bizweb_lms.attendance.dto.AttendancePenaltyProjection;
import com.kosign.bizweb_lms.attendance.dto.UserAttendanceInjection;
import com.kosign.bizweb_lms.attendance.model.Attendance;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    Optional<Attendance> findByUserAndDate(User user, LocalDate date);

    List<Attendance> findByUser(User user);

    @Query("SELECT u.id FROM Attendance a JOIN a.user u WHERE a.date = :date AND u.organization.id = :organizationId")
    List<Long> findEmployeeIdsWithAttendanceForDateAndOrganization(@Param("date") LocalDate date, @Param("organizationId") String organizationId);

    @Query("SELECT a FROM Attendance a JOIN a.user u WHERE u.organization = :organization AND a.date BETWEEN :startDate AND :endDate")
    Page<Attendance> findByUserOrganizationAndDateBetween(@Param("organization") Organization organization,
                                                          @Param("startDate") LocalDate startDate,
                                                          @Param("endDate") LocalDate endDate,
                                                          Pageable pageable);

    @Query("SELECT DISTINCT a FROM Attendance a " +
            "JOIN FETCH a.user u " +
            "LEFT JOIN FETCH a.scans " +
            "WHERE u.organization = :organization AND a.date BETWEEN :startDate AND :endDate")
    Page<Attendance> findByUserOrganizationAndDateBetweenWithScans(
            @Param("organization") Organization organization,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    @Query("SELECT DISTINCT a FROM Attendance a " +
            "JOIN FETCH a.user u " +
            "LEFT JOIN FETCH a.scans " +
            "LEFT JOIN FETCH u.department d " +
            "LEFT JOIN FETCH d.organization " +
            "WHERE u.organization = :organization AND a.date BETWEEN :startDate AND :endDate")
    Page<Attendance> findByUserOrganizationAndDateBetweenWithScansAndDepartment(
            @Param("organization") Organization organization,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    @Query("SELECT DISTINCT a FROM Attendance a " +
            "JOIN FETCH a.user u " +
            "LEFT JOIN FETCH a.scans " +
            "LEFT JOIN FETCH u.department d " +
            "WHERE d = :department AND a.date BETWEEN :startDate AND :endDate")
    Page<Attendance> findByDepartmentAndDateBetweenWithScans(
            @Param("department") Department department,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            Pageable pageable);

    List<Attendance> findByUserAndDateBetween(User user, LocalDate startDate, LocalDate endDate);

    Page<Attendance> findByUserAndDateBetween(User user, LocalDate startDate, LocalDate endDate, Pageable pageable);

    long countByUserAndDateBetween(User user, LocalDate startDate, LocalDate endDate);

    @Query("SELECT COUNT(a) FROM Attendance a WHERE a.user.organization = :organization AND a.date = :date AND SIZE(a.scans) > 0")
    long countPresentByOrganizationAndDate(@Param("organization") Organization organization, @Param("date") LocalDate date);

    @Query("SELECT COUNT(a) FROM Attendance a WHERE a.user.organization = :organization AND a.date = :date AND SIZE(a.scans) = 0")
    long countAbsentByOrganizationAndDate(@Param("organization") Organization organization, @Param("date") LocalDate date);

    @Query("SELECT COUNT(a) FROM Attendance a " +
            "WHERE a.user.organization = :organization " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) > 0")
    long countPresentByOrganizationAndDateRange(
            @Param("organization") Organization organization,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(a) FROM Attendance a " +
            "WHERE a.user.organization = :organization " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) = 0")
    long countAbsentByOrganizationAndDateRange(
            @Param("organization") Organization organization,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);


    @Query("SELECT COUNT(a) FROM Attendance a " +
            "WHERE a.user.department = :department " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) > 0")
    long countPresentByDepartmentAndDateRange(
            @Param("department") Department department,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(a) FROM Attendance a " +
            "WHERE a.user.department.name IN  :departmentNames " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) > 0")
    long countAllPresentByDepartmentAndDateRange(
            @Param("departmentNames") List<String> departmentNames,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(a) FROM Attendance a " +
            "WHERE a.user.department.name IN  :departmentNames " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) = 0")
    long countAllAbsentByDepartmentAndDateRange(
            @Param("departmentNames") List<String> departmentNames,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT COUNT(a) FROM Attendance a " +
            "WHERE a.user.department = :department " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) = 0")
    long countAbsentByDepartmentAndDateRange(
            @Param("department") Department department,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);


    @Query("SELECT DISTINCT a FROM Attendance a " +
            "JOIN FETCH a.user u " +
            "LEFT JOIN FETCH a.scans s" +
            "LEFT JOIN FETCH u.department d " +
            "LEFT JOIN FETCH d.organization " +
            "WHERE u.organization = :organization AND a.date BETWEEN :startDate AND :endDate AND (:userId IS NULL OR u.id = :userId)")
    Page<Attendance> findByUserOrganizationAndDateBetweenWithScansAndDepartmentWhereUserIdAndStatusType(
            @Param("organization") Organization organization,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("userId") Long userId,
            Pageable pageable);

    @Query("SELECT a FROM Attendance a" +
            " JOIN ManageUser m ON a.user.id = m.user.id " +
            " JOIN m.user u" +
            " WHERE m.manager.id = :managerId AND a.date BETWEEN :startDate AND :endDate AND (:userId IS NULL OR u.id = :userId)")
    Page<Attendance> findAttendanceByManagerIdWhereUserIdAndStatusType(
            @Param("managerId") Long managerId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("userId") Long userId,
            Pageable pageable);


    @Query("SELECT a FROM Attendance a " +
            "JOIN ManageUser m ON a.user.id = m.user.id " +
            "WHERE m.manager.id = :managerId AND a.date BETWEEN :startDate AND :endDate")
    Page<Attendance> findAttendanceByManagerId(@Param("managerId") Long managerId, @Param("startDate") LocalDate startDate,
                                               @Param("endDate") LocalDate endDate,
                                               Pageable pageable);


    @Query("SELECT COUNT(a) FROM Attendance a " +
            "JOIN a.userManager m " +
            "WHERE m.manager.id IN :managerIds " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) > 0")
    long countAllPresentByManagerIdsAndDateRange(
            @Param("managerIds") List<Long> managerIds,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);


    @Query("SELECT COUNT(a) FROM Attendance a " +
            "JOIN ManageUser m ON a.user.id = m.user.id " +
            "WHERE m.manager.id IN :managerIds " +
            "AND a.date BETWEEN :startDate AND :endDate " +
            "AND SIZE(a.scans) = 0")
    long countAllAbsentByManagerIdsAndDateRange(
            @Param("managerIds") List<Long> managerIds,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);


    @Query(value = """
            --[ADMIN] Attendance Management Summary Page
            SELECT
                B.LOGIN_ID, B.INTERNAL_ID,DepartmentName, B.FULL_NAME, B.profile_photo
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 5 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE1_5 --1~5 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 5 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME1_5 --1~5 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE5_15 --5~15 minute
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME5_15 --5~15 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 60 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE15_60 --15~60 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 60 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME15_60 --15~60 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE_IN_RANK60_OVER -- over 60min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME60_OVER
                 , SUM(MISS_IN) AS TOT_MISS_IN
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) >= 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 5 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT1_5 --1~5 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) >= 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 5 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME1_5 --1~5 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 15 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT5_15 --5~15 minute
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 15 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME5_15 --5~15 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 60 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT15_60 --15~60 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 60 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME15_60 --15~60 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 60 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT_OVER_60 -- over 60min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 60 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME_OVER_60
                 , SUM(EARLY_OUT) AS TOT_EARLY_OUT
                 , SUM(MISS_OUT) AS TOT_MISS_OUT
                 , COALESCE (SUM(EARLY_OUT_TIME::INTERVAL)::TEXT,'00:00:00') AS TOT_EARLY_OUT_TIME
                 , ROUND(
                       FLOOR(SUM(CASE WHEN LATE_IN = 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15 THEN 1 ELSE 0 END) / 4.0) * 0.25
                     + FLOOR(SUM(CASE WHEN LATE_IN = 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) >= 15 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) <= 60 THEN 1 ELSE 0 END) / 2.0) * 0.50
                     + SUM(CASE WHEN LATE_IN = 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60 THEN 1 ELSE 0 END) * 0.50
                     + SUM(CASE WHEN MISS_IN = 1 AND MISS_OUT = 0 THEN 1 ELSE 0 END) * 0.50
                     + SUM(CASE WHEN MISS_OUT = 1 AND MISS_IN = 0 THEN 1 ELSE 0 END) * 0.50
                     + SUM(CASE WHEN MISS_IN = 1 AND MISS_OUT = 1 THEN 1 ELSE 0 END) * 1.00
                   , 2) AS TOT_PENALTY
            FROM(
                        SELECT
                            A."date", A.LOGIN_ID, A.INTERNAL_ID,DepartmentName, A.FULL_NAME, A.PROFILE_PHOTO,
                            CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE A.CHECKIN END AS CHECKIN,
                            CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE A.CHECKOUT END AS CHECKOUT,
                            A.START_WORK_TIME, A.END_WORK_TIME,
                        CASE WHEN A.CHECKIN IS NOT NULL AND A.CHECKIN > A.START_WORK_TIME + INTERVAL '1 minute' and A.CHECKIN <= GREATEST('12:00:00'::time, A.START_WORK_TIME) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS LATE_IN,
                        CASE WHEN (A.CHECKIN IS NULL OR (A.CHECKIN IS NOT NULL AND A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) )) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_IN,
                        CASE WHEN A.CHECKOUT IS NOT NULL AND (A.CHECKOUT > '13:00:00' AND A.CHECKOUT < A.END_WORK_TIME) AND (DAY_IS NOT IN(0,6) ) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS EARLY_OUT,
                        CASE WHEN (A.CHECKOUT IS NULL OR  A.CHECKOUT< '13:00:00') AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_OUT,
                        CASE WHEN A.CHECKIN <= A.START_WORK_TIME + INTERVAL '1 minute' OR  A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1 THEN '00:00:00' ELSE (A.CHECKIN::TIME - A.START_WORK_TIME::TIME) END AS LATE_TIME,
                        CASE WHEN (A.CHECKOUT >= A.END_WORK_TIME OR  A.CHECKOUT< '13:00:00')  OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1 THEN '00:00:00'  ELSE (A.END_WORK_TIME::TIME - A.CHECKOUT::TIME) END AS EARLY_OUT_TIME,
                        case when EXCLUDE_DATE = 1 then a.EXCLUDE_DATE_REASON else CASE WHEN DAY_IS IN(0,6) THEN 'WEEKEND' ELSE CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) ELSE 'WEEKDAY' END end end AS DAY_IS
                            FROM(
                                    SELECT
                                        A."date", U.LOGIN_ID, D.NAME AS DepartmentName, U.INTERNAL_ID, U.FULL_NAME, U.PROFILE_PHOTO,
                                        CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                                        CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME)  AS END_WORK_TIME,
                                        MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                                        MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                                        (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                                        -- Check for ACCEPTED AM leave (morning shift) - affects Check In only
                                        -- AM leave applies on: 
                                        --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day, AM only if single day)
                                        --   - End date with END_SHIFT = 0/MORNING (AM only)
                                        --   - Middle days (full day)
                                        --   - Single day with START_SHIFT = 0/MORNING (AM only)
                                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                            AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                                 OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)  -- Single day: START_DATE with MORNING = AM only
                                                 OR (A."date" = L.END_DATE AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with MORNING = AM only
                                                 OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                                 )) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                                        -- Check for ACCEPTED PM leave (afternoon shift) - affects Check Out only
                                        -- PM leave applies on:
                                        --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day)
                                        --   - Start date with START_SHIFT = 1/EVENING (PM only)
                                        --   - End date with END_SHIFT = 1/EVENING (full day if multi-day, PM only if single day)
                                        --   - Middle days (full day)
                                        --   - Single day with END_SHIFT = 1/EVENING (PM only)
                                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
                                            AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                                 OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- START_DATE with EVENING = PM only
                                                 OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with EVENING = full day
                                                 OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE = L.END_DATE)  -- Single day: END_DATE with EVENING = PM only
                                                 OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                                 )) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                                EXTRACT(DOW FROM A."date") as DAY_IS, --0:Sunday, 6:Saturday
                                (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                                (CASE WHEN (select  1 from ATT_EXCEPT t where  USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE )=1 THEN 1 ELSE 0 end) AS EXCLUDE_DATE,
                                (select reason from ATT_EXCEPT t where USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE) as EXCLUDE_DATE_REASON
                            FROM USERS U LEFT JOIN ATTENDANCES A ON U.ID = A.USER_ID
                                         LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                                         LEFT JOIN DEPARTMENT D ON U.DEPARTMENT_ID = D.ID
                            WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID
                              AND U.ACTIVE_STATUS = 'Y'
                              AND (
                                    :LOGIN_ID IS NULL
                                    OR U.LOGIN_ID IN (:LOGIN_ID)
                                )
                              AND (
                                :DEPARTMENT_CODE IS NULL
                                    OR :DEPARTMENT_CODE = ''
                                    OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                                )
                            GROUP BY U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME,U.PROFILE_PHOTO,A."date",START_WORK_TIME,END_WORK_TIME ,U.ID) A
                ) B
            --WHERE  B.FULL_NAME ILIKE '%' || :SEARCHWORD || '%' -- when search
            GROUP BY B.LOGIN_ID,B.INTERNAL_ID,DepartmentName,B.FULL_NAME, B.PROFILE_PHOTO ORDER BY DepartmentName, B.INTERNAL_ID;
            """, nativeQuery = true)
    List<AttendanceLedgerProjection> findByUserOrganizationAndDateBetweenWithScansAndDepartmentByHR(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("DEPARTMENT_CODE") String dvsn_CD,
            @Param("LOGIN_ID") List<String> loginId
    );

    @Query(value = """
            ------[Manager] Attendance Management Summary Page
            SELECT
                B.LOGIN_ID, B.INTERNAL_ID, DepartmentName, B.FULL_NAME, B.profile_photo
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 5 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE1_5 --1~5 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 5 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME1_5 --1~5 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE5_15 --5~15 minute
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME5_15 --5~15 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 60 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE15_60 --15~60 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 60 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME15_60 --15~60 min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60 THEN LATE_IN ELSE 0 END )::TEXT AS TOT_LATE_IN_RANK60_OVER -- over 60min
                 , SUM( CASE WHEN  (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60 THEN LATE_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_LATE_TIME60_OVER
                 , SUM(MISS_IN) AS TOT_MISS_IN
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) >= 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 5 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT1_5 --1~5 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) >= 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 5 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME1_5 --1~5 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 15 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT5_15 --5~15 minute
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 5 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 15 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME5_15 --5~15 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 60 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT15_60 --15~60 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 15 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) <= 60 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME15_60 --15~60 min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 60 THEN 1 ELSE 0 END )::TEXT AS TOT_EARLY_OUT_OVER_60 -- over 60min
                 , SUM( CASE WHEN EARLY_OUT = 1 AND (EXTRACT(EPOCH FROM EARLY_OUT_TIME::interval) / 60) > 60 THEN EARLY_OUT_TIME::interval ELSE '00:00:00'::interval END )::TEXT AS TOT_EARLY_OUT_TIME_OVER_60           
                 , SUM(EARLY_OUT) AS TOT_EARLY_OUT
                 , SUM(MISS_OUT) AS TOT_MISS_OUT
                 , COALESCE (SUM(EARLY_OUT_TIME::INTERVAL)::TEXT,'00:00:00') AS TOT_EARLY_OUT_TIME
                 , ROUND(
                       FLOOR(SUM(CASE WHEN LATE_IN = 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15 THEN 1 ELSE 0 END) / 4.0) * 0.25
                     + FLOOR(SUM(CASE WHEN LATE_IN = 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) >= 15 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) <= 60 THEN 1 ELSE 0 END) / 2.0) * 0.50
                     + SUM(CASE WHEN LATE_IN = 1 AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60 THEN 1 ELSE 0 END) * 0.50
                     + SUM(CASE WHEN MISS_IN = 1 AND MISS_OUT = 0 THEN 1 ELSE 0 END) * 0.50
                     + SUM(CASE WHEN MISS_OUT = 1 AND MISS_IN = 0 THEN 1 ELSE 0 END) * 0.50
                     + SUM(CASE WHEN MISS_IN = 1 AND MISS_OUT = 1 THEN 1 ELSE 0 END) * 1.00
                   , 2) AS TOT_PENALTY
            FROM(
                        SELECT
                            A."date", A.LOGIN_ID, A.INTERNAL_ID, A.NAME AS DepartmentName, A.FULL_NAME, A.PROFILE_PHOTO,
                            CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE A.CHECKIN END AS CHECKIN,
                            CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE A.CHECKOUT END AS CHECKOUT,
                            A.START_WORK_TIME, A.END_WORK_TIME,
                        CASE WHEN A.CHECKIN IS NOT NULL AND A.CHECKIN > A.START_WORK_TIME + INTERVAL '1 minute' and A.CHECKIN <= GREATEST('12:00:00'::time, A.START_WORK_TIME) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS LATE_IN,
                        CASE WHEN (A.CHECKIN IS NULL OR (A.CHECKIN IS NOT NULL AND A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) )) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_IN,
                        CASE WHEN A.CHECKOUT IS NOT NULL AND (A.CHECKOUT > '13:00:00' AND A.CHECKOUT < A.END_WORK_TIME) AND (DAY_IS NOT IN(0,6) ) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS EARLY_OUT,
                        CASE WHEN (A.CHECKOUT IS NULL OR  A.CHECKOUT< '13:00:00') AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_OUT,
                        CASE WHEN A.CHECKIN <= A.START_WORK_TIME + INTERVAL '1 minute' OR  A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1 THEN '00:00:00' ELSE (A.CHECKIN::TIME - A.START_WORK_TIME::TIME) END AS LATE_TIME,
                        CASE WHEN (A.CHECKOUT >= A.END_WORK_TIME OR  A.CHECKOUT< '13:00:00')  OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1 THEN '00:00:00'  ELSE (A.END_WORK_TIME::TIME - A.CHECKOUT::TIME) END AS EARLY_OUT_TIME,
                        case when EXCLUDE_DATE = 1 then a.EXCLUDE_DATE_REASON else CASE WHEN DAY_IS IN(0,6) THEN 'WEEKEND' ELSE CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) ELSE 'WEEKDAY' END end end AS DAY_IS
                            FROM(
                                    SELECT
                                        A."date", U.LOGIN_ID, U.INTERNAL_ID, D.NAME, U.FULL_NAME, U.PROFILE_PHOTO,
                                        CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                                        CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME)  AS END_WORK_TIME,
                                        MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                                        MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                                        (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                                        -- Check for ACCEPTED AM leave (morning shift) - affects Check In only
                                        -- AM leave applies on: 
                                        --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day, AM only if single day)
                                        --   - End date with END_SHIFT = 0/MORNING (AM only)
                                        --   - Middle days (full day)
                                        --   - Single day with START_SHIFT = 0/MORNING (AM only)
                                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                            AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                                 OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)  -- Single day: START_DATE with MORNING = AM only
                                                 OR (A."date" = L.END_DATE AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with MORNING = AM only
                                                 OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                                 )) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                                        -- Check for ACCEPTED PM leave (afternoon shift) - affects Check Out only
                                        -- PM leave applies on:
                                        --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day)
                                        --   - Start date with START_SHIFT = 1/EVENING (PM only)
                                        --   - End date with END_SHIFT = 1/EVENING (full day if multi-day, PM only if single day)
                                        --   - Middle days (full day)
                                        --   - Single day with END_SHIFT = 1/EVENING (PM only)
                                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
                                            AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                                 OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- START_DATE with EVENING = PM only
                                                 OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with EVENING = full day
                                                 OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE = L.END_DATE)  -- Single day: END_DATE with EVENING = PM only
                                                 OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                                 )) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                                EXTRACT(DOW FROM A."date") as DAY_IS, --0:Sunday, 6:Saturday
                                (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                                (CASE WHEN (select  1 from ATT_EXCEPT t where  USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE )=1 THEN 1 ELSE 0 end) AS EXCLUDE_DATE,
                                (select reason from ATT_EXCEPT t where USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE) as EXCLUDE_DATE_REASON
                            FROM USERS U LEFT JOIN ATTENDANCES A ON U.ID = A.USER_ID
                                         LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                                         LEFT JOIN DEPARTMENT D ON U.DEPARTMENT_ID = D.ID
                            WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID
                              AND U.ACTIVE_STATUS = 'Y'
                              AND U.DEPARTMENT_ID =:DEPARTMENT_ID --(when select department name get department cd input here)
                            GROUP BY U.LOGIN_ID, U.INTERNAL_ID, D.NAME, U.FULL_NAME,U.PROFILE_PHOTO,A."date",START_WORK_TIME,END_WORK_TIME ,U.ID) A
                ) B
            --WHERE  B.FULL_NAME ILIKE '%' || :SEARCHWORD || '%' -- when search
            GROUP BY B.LOGIN_ID,B.INTERNAL_ID,DepartmentName, B.FULL_NAME, B.PROFILE_PHOTO ORDER BY B.INTERNAL_ID;
            """, nativeQuery = true)
    List<AttendanceLedgerProjection> findByUserOrganizationAndDateBetweenWithScansAndDepartmentByMG(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("DEPARTMENT_ID") Long departmentId
    );

    @Query(value = """
            ------[ADMIN/MANAGER] Attendance Management Detail Page
            SELECT * FROM (
            SELECT
                A.ID, A."date", A.LOGIN_ID, A.INTERNAL_ID,A.NAME AS DepartmentName, A.FULL_NAME, A.PROFILE_PHOTO,
                CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE A.CHECKIN END AS CHECKIN,
                CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE A.CHECKOUT END AS CHECKOUT,
                A.START_WORK_TIME, A.END_WORK_TIME,
                CASE WHEN A.CHECKIN IS NOT NULL AND A.CHECKIN > A.START_WORK_TIME + INTERVAL '1 minute' and A.CHECKIN <= GREATEST('12:00:00'::time, A.START_WORK_TIME) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS LATE_IN,
                CASE WHEN (A.CHECKIN IS NULL OR (A.CHECKIN IS NOT NULL AND A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) )) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_IN,
                CASE WHEN A.CHECKOUT IS NOT NULL AND (A.CHECKOUT > '13:00:00' AND A.CHECKOUT < A.END_WORK_TIME) AND (DAY_IS NOT IN(0,6) ) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS EARLY_OUT,
                CASE WHEN (A.CHECKOUT IS NULL OR  A.CHECKOUT< '13:00:00') AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_OUT,
                CASE WHEN A.CHECKIN <= A.START_WORK_TIME + INTERVAL '1 minute' OR A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.CHECKIN::time - A.START_WORK_TIME::time),'00:00:00')::time END AS LATE_TIME,
                CASE WHEN (A.CHECKOUT >= A.END_WORK_TIME OR A.CHECKOUT < '13:00:00') OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.END_WORK_TIME::time - A.CHECKOUT::time), '00:00:00')::time END AS EARLY_OUT_TIME,
                -- case when EXCLUDE_DATE = 1 then a.EXCLUDE_DATE_REASON else CASE WHEN DAY_IS IN(0,6) THEN 'WEEKEND' ELSE CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD')) ELSE 'WEEKDAY' END end end AS DAY_IS
                CASE
                    WHEN EXCLUDE_DATE = 1 THEN CONCAT('[Exception Day] ', A.EXCLUDE_DATE_REASON)
                    ELSE ''
                END AS EXP_DAY,
                CASE
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 1 THEN CONCAT('[Leave Full Day] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 0 THEN CONCAT('[Leave AM, Work PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 0 AND IS_PM_LEAVE = 1 THEN CONCAT('[Work AM, Leave PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 THEN CONCAT('[Leave] ', A.LEAVE_REASON)
                    ELSE ''
                END AS REASON,
                CASE WHEN DAY_IS IN (0,6) THEN 'WEEKEND' ELSE 'WEEKDAY'  END AS DAY_NAME,
                CASE WHEN A."date" IS NULL THEN '' ELSE (SELECT TO_CHAR(A."date", 'DAY')) END AS DAY_OF_WEEK,
                CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) ELSE '' END AS HOLIDAYS
                    FROM(
                            SELECT
                                A.ID, A."date", U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME, U.PROFILE_PHOTO,
                                CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                                CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME)  AS END_WORK_TIME,
                                MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                                MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                                (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                                (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                                -- Check for ACCEPTED AM leave (morning shift) - affects Check In only
                                -- AM leave applies on:
                                --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day, AM only if single day)
                                --   - End date with END_SHIFT = 0/MORNING (AM only)
                                --   - Middle days (full day)
                                --   - Single day with START_SHIFT = 0/MORNING (AM only)
                                (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                    AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                         OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)  -- Single day: START_DATE with MORNING = AM only
                                         OR (A."date" = L.END_DATE AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with MORNING = AM only
                                         OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                         )) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                                -- Check for ACCEPTED PM leave (afternoon shift) - affects Check Out only
                                -- PM leave applies on:
                                --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day)
                                --   - Start date with START_SHIFT = 1/EVENING (PM only)
                                --   - End date with END_SHIFT = 1/EVENING (full day if multi-day, PM only if single day)
                                --   - Middle days (full day)
                                --   - Single day with END_SHIFT = 1/EVENING (PM only)
                                (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
                                    AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                         OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- START_DATE with EVENING = PM only
                                         OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with EVENING = full day
                                         OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE = L.END_DATE)  -- Single day: END_DATE with EVENING = PM only
                                         OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                         )) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                        EXTRACT(DOW FROM A."date") as DAY_IS, --0:Sunday, 6:Saturday
                        (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                        (CASE WHEN (select  1 from ATT_EXCEPT t where  USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE )=1 THEN 1 ELSE 0 end) AS EXCLUDE_DATE,
                        (select reason from ATT_EXCEPT t where USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE) as EXCLUDE_DATE_REASON
                    FROM USERS U LEFT JOIN ATTENDANCES A ON U.ID = A.USER_ID
                                 LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                                 LEFT JOIN DEPARTMENT D ON U.DEPARTMENT_ID = D.ID
                    WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID AND U.LOGIN_ID =:USER_ID
                    -- AND U.DEPARTMENT_ID =:DEPARTMENT_ID --(when select department name get department cd input here)
                    GROUP BY U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME,U.PROFILE_PHOTO,A."date",START_WORK_TIME,END_WORK_TIME ,U.ID,A.ID ORDER BY A.DATE DESC) A
            ) B
            WHERE (CAST(:FILTER AS TEXT) IS NULL OR :FILTER = ''
                OR (:FILTER LIKE '%LT15%'      AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 < 15)
                OR (:FILTER LIKE '%15TO60%'     AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 >= 15
                                                                  AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 <= 60)
                OR (:FILTER LIKE '%GT60%'       AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 > 60)
                OR (:FILTER LIKE '%MISS_IN%'    AND B.MISS_IN = 1 AND B.MISS_OUT = 0)
                OR (:FILTER LIKE '%MISS_OUT%'   AND B.MISS_OUT = 1 AND B.MISS_IN = 0)
                OR (:FILTER LIKE '%MISS_BOTH%'  AND B.MISS_IN = 1 AND B.MISS_OUT = 1)
            );
            """, nativeQuery = true)
    List<AttendanceDailySummaryDtoInjection> findByUserOrganizationAndDateBetweenWithScansAndDepartmentWhereUserId(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("USER_ID") String loginId,
            @Param("FILTER") String filter
    );

    @Query(value = """
            ------[Overall] Attendance Management Detail Page
            SELECT * FROM (
            SELECT
                A."date", A.LOGIN_ID, A.INTERNAL_ID,
                CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE A.CHECKIN END AS CHECKIN,
                CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE A.CHECKOUT END AS CHECKOUT,
                A.START_WORK_TIME, A.END_WORK_TIME,
                CASE WHEN A.CHECKIN IS NOT NULL AND A.CHECKIN > A.START_WORK_TIME + INTERVAL '1 minute' and A.CHECKIN <= GREATEST('12:00:00'::time, A.START_WORK_TIME) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS LATE_IN,
                CASE WHEN (A.CHECKIN IS NULL OR (A.CHECKIN IS NOT NULL AND A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) )) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_IN,
                CASE WHEN A.CHECKOUT IS NOT NULL AND (A.CHECKOUT > '13:00:00' AND A.CHECKOUT < A.END_WORK_TIME) AND (DAY_IS NOT IN(0,6) ) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS EARLY_OUT,
                CASE WHEN (A.CHECKOUT IS NULL OR  A.CHECKOUT< '13:00:00') AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_OUT,
                CASE WHEN A.CHECKIN <= A.START_WORK_TIME + INTERVAL '1 minute' OR A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.CHECKIN::time - A.START_WORK_TIME::time),'00:00:00')::time END AS LATE_TIME,
                CASE WHEN (A.CHECKOUT >= A.END_WORK_TIME OR A.CHECKOUT < '13:00:00') OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.END_WORK_TIME::time - A.CHECKOUT::time), '00:00:00')::time END AS EARLY_OUT_TIME,
                -- case when EXCLUDE_DATE = 1 then a.EXCLUDE_DATE_REASON else CASE WHEN DAY_IS IN(0,6) THEN 'WEEKEND' ELSE CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD')) ELSE 'WEEKDAY' END end end AS DAY_IS
                CASE WHEN EXCLUDE_DATE = 1 THEN CONCAT('[Exception Day] ', A.EXCLUDE_DATE_REASON)
                    ELSE ''
                END AS EXP_DAY,
                CASE
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 1 THEN CONCAT('[Leave Full Day] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 0 THEN CONCAT('[Leave AM, Work PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 0 AND IS_PM_LEAVE = 1 THEN CONCAT('[Work AM, Leave PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 THEN CONCAT('[Leave] ', A.LEAVE_REASON)
                ELSE '' END AS REASON,
                CASE WHEN DAY_IS IN (0,6) THEN 'WEEKEND' ELSE 'WEEKDAY'  END AS DAY_NAME,
                CASE WHEN A."date" IS NULL THEN '' ELSE (SELECT TO_CHAR(A."date", 'DAY')) END AS DAY_OF_WEEK,
                CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) ELSE '' END AS HOLIDAYS
            FROM(
                    SELECT
                        A."date", U.LOGIN_ID, U.INTERNAL_ID,
                        CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                        CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME)  AS END_WORK_TIME,
                        MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                        MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                        (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                        -- Check for ACCEPTED AM leave (morning shift) - affects Check In only
                        -- AM leave applies on: 
                        --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day, AM only if single day)
                        --   - End date with END_SHIFT = 0/MORNING (AM only)
                        --   - Middle days (full day)
                        --   - Single day with START_SHIFT = 0/MORNING (AM only)
                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                            AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                 OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)  -- Single day: START_DATE with MORNING = AM only
                                 OR (A."date" = L.END_DATE AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with MORNING = AM only
                                 OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                 )) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                        -- Check for ACCEPTED PM leave (afternoon shift) - affects Check Out only
                        -- PM leave applies on:
                        --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day)
                        --   - Start date with START_SHIFT = 1/EVENING (PM only)
                        --   - End date with END_SHIFT = 1/EVENING (full day if multi-day, PM only if single day)
                        --   - Middle days (full day)
                        --   - Single day with END_SHIFT = 1/EVENING (PM only)
                        (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
                            AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                 OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- START_DATE with EVENING = PM only
                                 OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with EVENING = full day
                                 OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE = L.END_DATE)  -- Single day: END_DATE with EVENING = PM only
                                 OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                 )) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                        EXTRACT(DOW FROM A."date") as DAY_IS, --0:Sunday, 6:Saturday
                        (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                        (CASE WHEN (select  1 from ATT_EXCEPT t where  USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE )=1 THEN 1 ELSE 0 end) AS EXCLUDE_DATE,
                        (select reason from ATT_EXCEPT t where USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE) as EXCLUDE_DATE_REASON
                    FROM USERS U LEFT JOIN ATTENDANCES A ON U.ID = A.USER_ID
                                 LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                    WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID AND U.LOGIN_ID =:USER_ID
                    -- AND U.DEPARTMENT_ID =:DEPARTMENT_ID --(when select department name get department cd input here)
                    GROUP BY U.LOGIN_ID, U.INTERNAL_ID, A."date",START_WORK_TIME,END_WORK_TIME ,U.ID ORDER BY A.DATE DESC) A
            ) B
            WHERE (CAST(:FILTER AS TEXT) IS NULL OR :FILTER = ''
                OR (:FILTER LIKE '%LT15%'      AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 < 15)
                OR (:FILTER LIKE '%15TO60%'     AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 >= 15
                                                                  AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 <= 60)
                OR (:FILTER LIKE '%GT60%'       AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 > 60)
                OR (:FILTER LIKE '%MISS_IN%'    AND B.MISS_IN = 1 AND B.MISS_OUT = 0)
                OR (:FILTER LIKE '%MISS_OUT%'   AND B.MISS_OUT = 1 AND B.MISS_IN = 0)
                OR (:FILTER LIKE '%MISS_BOTH%'  AND B.MISS_IN = 1 AND B.MISS_OUT = 1)
            );
            """, nativeQuery = true)
    List<UserAttendanceInjection> findByDateBetweenWithScansAndDepartmentWhereUserId(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("USER_ID") String loginId,
            @Param("FILTER") String filter
    );

    @Query(value = """
                ------[ADMIN] Attendance Management Detail Page
                SELECT * FROM (
                SELECT
                    A."date", A.LOGIN_ID, A.INTERNAL_ID,A.NAME AS DepartmentName, A.FULL_NAME,
                    CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE A.CHECKIN END AS CHECKIN,
                    CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE A.CHECKOUT END AS CHECKOUT,
                    A.START_WORK_TIME, A.END_WORK_TIME,
                    CASE WHEN A.CHECKIN IS NOT NULL AND A.CHECKIN > A.START_WORK_TIME + INTERVAL '1 minute' and A.CHECKIN <= GREATEST('12:00:00'::time, A.START_WORK_TIME) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS LATE_IN,
                    CASE WHEN (A.CHECKIN IS NULL OR (A.CHECKIN IS NOT NULL AND A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) )) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_IN,
                    CASE WHEN A.CHECKOUT IS NOT NULL AND (A.CHECKOUT > '13:00:00' AND A.CHECKOUT < A.END_WORK_TIME) AND (DAY_IS NOT IN(0,6) ) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS EARLY_OUT,
                    CASE WHEN (A.CHECKOUT IS NULL OR  A.CHECKOUT< '13:00:00') AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_OUT,
                    CASE WHEN A.CHECKIN <= A.START_WORK_TIME + INTERVAL '1 minute' OR A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.CHECKIN::time - A.START_WORK_TIME::time),'00:00:00')::time END AS LATE_TIME,
                    CASE WHEN (A.CHECKOUT >= A.END_WORK_TIME OR A.CHECKOUT < '13:00:00') OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.END_WORK_TIME::time - A.CHECKOUT::time), '00:00:00')::time END AS EARLY_OUT_TIME,
                    -- case when EXCLUDE_DATE = 1 then a.EXCLUDE_DATE_REASON else CASE WHEN DAY_IS IN(0,6) THEN 'WEEKEND' ELSE CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD')) ELSE 'WEEKDAY' END end end AS DAY_IS
                    CASE
                    WHEN EXCLUDE_DATE = 1 THEN CONCAT('[Exception Day] ', A.EXCLUDE_DATE_REASON)
                    ELSE ''
                END AS EXP_DAY,
                CASE
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 1 THEN CONCAT('[Leave Full Day] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 0 THEN CONCAT('[Leave AM, Work PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 0 AND IS_PM_LEAVE = 1 THEN CONCAT('[Work AM, Leave PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 THEN CONCAT('[Leave] ', A.LEAVE_REASON)
                    ELSE ''
                END AS REASON,
                    CASE WHEN DAY_IS IN (0,6) THEN 'WEEKEND' ELSE 'WEEKDAY'  END AS DAY_NAME,
                    CASE WHEN A."date" IS NULL THEN '' ELSE (SELECT TO_CHAR(A."date", 'DAY')) END AS DAY_OF_WEEK,
                    CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) ELSE '' END AS HOLIDAYS
                FROM(
                        SELECT
                            A."date", U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME, U.PROFILE_PHOTO,
                            CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                            CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME)  AS END_WORK_TIME,
                            MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                            MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                            (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                            -- Check for ACCEPTED AM leave (morning shift) - affects Check In only
                            -- AM leave applies on:
                            --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day, AM only if single day)
                            --   - End date with END_SHIFT = 0/MORNING (AM only)
                            --   - Middle days (full day)
                            --   - Single day with START_SHIFT = 0/MORNING (AM only)
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                     OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)  -- Single day: START_DATE with MORNING = AM only
                                     OR (A."date" = L.END_DATE AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with MORNING = AM only
                                     OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                     )) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                            -- Check for ACCEPTED PM leave (afternoon shift) - affects Check Out only
                            -- PM leave applies on:
                            --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day)
                            --   - Start date with START_SHIFT = 1/EVENING (PM only)
                            --   - End date with END_SHIFT = 1/EVENING (full day if multi-day, PM only if single day)
                            --   - Middle days (full day)
                            --   - Single day with END_SHIFT = 1/EVENING (PM only)
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
                                AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                     OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- START_DATE with EVENING = PM only
                                     OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with EVENING = full day
                                     OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE = L.END_DATE)  -- Single day: END_DATE with EVENING = PM only
                                     OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                     )) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                            EXTRACT(DOW FROM A."date") as DAY_IS, --0:Sunday, 6:Saturday
                            (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                            (CASE WHEN (select  1 from ATT_EXCEPT t where  USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE )=1 THEN 1 ELSE 0 end) AS EXCLUDE_DATE,
                            (select reason from ATT_EXCEPT t where USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE) as EXCLUDE_DATE_REASON
                        FROM USERS U LEFT JOIN ATTENDANCES A ON U.ID = A.USER_ID
                                     LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                                     LEFT JOIN DEPARTMENT D ON U.DEPARTMENT_ID = D.ID
                        WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID
                      AND U.ACTIVE_STATUS = 'Y'
                      AND (
                            :LOGIN_ID IS NULL
                            OR U.LOGIN_ID IN (:LOGIN_ID)
                        )
                      AND (
                        :DEPARTMENT_CODE IS NULL
                            OR :DEPARTMENT_CODE = ''
                            OR D.DEPARTMENT_CODE ILIKE CONCAT('%', :DEPARTMENT_CODE, '%')
                        )
                        -- AND U.DEPARTMENT_ID =:DEPARTMENT_ID --(when select department name get department cd input here)
                        GROUP BY U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME,A."date",START_WORK_TIME,END_WORK_TIME,U.ID ORDER BY D.NAME, U.INTERNAL_ID, A.DATE DESC) A
                ) B
                WHERE (CAST(:FILTER AS TEXT) IS NULL OR :FILTER = ''
                    OR (:FILTER LIKE '%LT15%'      AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 < 15)
                    OR (:FILTER LIKE '%15TO60%'     AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 >= 15
                                                                      AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 <= 60)
                    OR (:FILTER LIKE '%GT60%'       AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 > 60)
                    OR (:FILTER LIKE '%MISS_IN%'    AND B.MISS_IN = 1 AND B.MISS_OUT = 0)
                    OR (:FILTER LIKE '%MISS_OUT%'   AND B.MISS_OUT = 1 AND B.MISS_IN = 0)
                    OR (:FILTER LIKE '%MISS_BOTH%'  AND B.MISS_IN = 1 AND B.MISS_OUT = 1)
                );
            """, nativeQuery = true)
    List<AttendanceDailySummaryDtoInjection> findByDateBetweenWithMultiSelectWhereUserIds(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("LOGIN_ID") List<String> loginId,
            @Param("DEPARTMENT_CODE") String dvsn_CD,
            @Param("FILTER") String filter
    );

    @Query(value = """
                ------[MG] Attendance Management Detail Page
                SELECT * FROM (
                SELECT
                    A."date", A.LOGIN_ID, A.INTERNAL_ID,A.NAME AS DepartmentName, A.FULL_NAME,
                    CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE A.CHECKIN END AS CHECKIN,
                    CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE A.CHECKOUT END AS CHECKOUT,
                    A.START_WORK_TIME, A.END_WORK_TIME,
                    CASE WHEN A.CHECKIN IS NOT NULL AND A.CHECKIN > A.START_WORK_TIME + INTERVAL '1 minute' and A.CHECKIN <= GREATEST('12:00:00'::time, A.START_WORK_TIME) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS LATE_IN,
                    CASE WHEN (A.CHECKIN IS NULL OR (A.CHECKIN IS NOT NULL AND A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) )) AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_IN,
                    CASE WHEN A.CHECKOUT IS NOT NULL AND (A.CHECKOUT > '13:00:00' AND A.CHECKOUT < A.END_WORK_TIME) AND (DAY_IS NOT IN(0,6) ) AND IS_HOLIDAY = 0 and EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS EARLY_OUT,
                    CASE WHEN (A.CHECKOUT IS NULL OR  A.CHECKOUT< '13:00:00') AND (DAY_IS NOT IN(0,6)) AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0 THEN 1 ELSE 0 END AS MISS_OUT,
                    CASE WHEN A.CHECKIN <= A.START_WORK_TIME + INTERVAL '1 minute' OR A.CHECKIN > GREATEST('12:00:00'::time, A.START_WORK_TIME) OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.CHECKIN::time - A.START_WORK_TIME::time),'00:00:00')::time END AS LATE_TIME,
                    CASE WHEN (A.CHECKOUT >= A.END_WORK_TIME OR A.CHECKOUT < '13:00:00') OR (DAY_IS IN(0,6)) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1 THEN '00:00:00'::time ELSE COALESCE((A.END_WORK_TIME::time - A.CHECKOUT::time), '00:00:00')::time END AS EARLY_OUT_TIME,
                    -- case when EXCLUDE_DATE = 1 then a.EXCLUDE_DATE_REASON else CASE WHEN DAY_IS IN(0,6) THEN 'WEEKEND' ELSE CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD')) ELSE 'WEEKDAY' END end end AS DAY_IS
                    CASE
                    WHEN EXCLUDE_DATE = 1 THEN CONCAT('[Exception Day] ', A.EXCLUDE_DATE_REASON)
                    ELSE ''
                END AS EXP_DAY,
                CASE
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 1 THEN CONCAT('[Leave Full Day] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 1 AND IS_PM_LEAVE = 0 THEN CONCAT('[Leave AM, Work PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 AND IS_AM_LEAVE = 0 AND IS_PM_LEAVE = 1 THEN CONCAT('[Work AM, Leave PM] ', A.LEAVE_REASON)
                    WHEN IS_LEAVE = 1 THEN CONCAT('[Leave] ', A.LEAVE_REASON)
                    ELSE ''
                END AS REASON,
                    CASE WHEN DAY_IS IN (0,6) THEN 'WEEKEND' ELSE 'WEEKDAY'  END AS DAY_NAME,
                    CASE WHEN A."date" IS NULL THEN '' ELSE (SELECT TO_CHAR(A."date", 'DAY')) END AS DAY_OF_WEEK,
                    CASE WHEN IS_HOLIDAY=1 THEN (SELECT NAME FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) ELSE '' END AS HOLIDAYS
                FROM(
                        SELECT
                            A."date", U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME, U.PROFILE_PHOTO,
                            CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                            CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME)  AS END_WORK_TIME,
                            MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                            MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                            (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                            -- Check for ACCEPTED AM leave (morning shift) - affects Check In only
                            -- AM leave applies on:
                            --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day, AM only if single day)
                            --   - End date with END_SHIFT = 0/MORNING (AM only)
                            --   - Middle days (full day)
                            --   - Single day with START_SHIFT = 0/MORNING (AM only)
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                     OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)  -- Single day: START_DATE with MORNING = AM only
                                     OR (A."date" = L.END_DATE AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with MORNING = AM only
                                     OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                     )) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                            -- Check for ACCEPTED PM leave (afternoon shift) - affects Check Out only
                            -- PM leave applies on:
                            --   - Start date with START_SHIFT = 0/MORNING (full day if multi-day)
                            --   - Start date with START_SHIFT = 1/EVENING (PM only)
                            --   - End date with END_SHIFT = 1/EVENING (full day if multi-day, PM only if single day)
                            --   - Middle days (full day)
                            --   - Single day with END_SHIFT = 1/EVENING (PM only)
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE 
                                AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)  -- Multi-day: START_DATE with MORNING = full day
                                     OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)  -- START_DATE with EVENING = PM only
                                     OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE != L.END_DATE)  -- Multi-day: END_DATE with EVENING = full day
                                     OR (A."date" = L.END_DATE AND L.END_SHIFT = 1 AND L.START_DATE = L.END_DATE)  -- Single day: END_DATE with EVENING = PM only
                                     OR (A."date" > L.START_DATE AND A."date" < L.END_DATE)  -- Middle days = full day
                                     )) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                            EXTRACT(DOW FROM A."date") as DAY_IS, --0:Sunday, 6:Saturday
                            (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                            (CASE WHEN (select  1 from ATT_EXCEPT t where  USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE )=1 THEN 1 ELSE 0 end) AS EXCLUDE_DATE,
                            (select reason from ATT_EXCEPT t where USER_ID=U.ID and A."date" between t.START_DATE and t.END_DATE) as EXCLUDE_DATE_REASON
                        FROM USERS U LEFT JOIN ATTENDANCES A ON U.ID = A.USER_ID
                                     LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                                     LEFT JOIN DEPARTMENT D ON U.DEPARTMENT_ID = D.ID
                        WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID
                      AND U.ACTIVE_STATUS = 'Y'
                      AND U.DEPARTMENT_ID =:DEPARTMENT_ID
                      AND (
                            :LOGIN_ID IS NULL
                            OR U.LOGIN_ID IN (:LOGIN_ID)
                      )
                        -- AND U.DEPARTMENT_ID =:DEPARTMENT_ID --(when select department name get department cd input here)
                        GROUP BY U.LOGIN_ID, U.INTERNAL_ID,D.NAME, U.FULL_NAME,A."date",START_WORK_TIME,END_WORK_TIME ,U.ID ORDER BY U.INTERNAL_ID, A.DATE DESC) A
                ) B
                WHERE (CAST(:FILTER AS TEXT) IS NULL OR :FILTER = ''
                    OR (:FILTER LIKE '%LT15%'      AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 < 15)
                    OR (:FILTER LIKE '%15TO60%'     AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 >= 15
                                                                      AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 <= 60)
                    OR (:FILTER LIKE '%GT60%'       AND B.LATE_IN = 1 AND EXTRACT(EPOCH FROM B.LATE_TIME::interval) / 60 > 60)
                    OR (:FILTER LIKE '%MISS_IN%'    AND B.MISS_IN = 1 AND B.MISS_OUT = 0)
                    OR (:FILTER LIKE '%MISS_OUT%'   AND B.MISS_OUT = 1 AND B.MISS_IN = 0)
                    OR (:FILTER LIKE '%MISS_BOTH%'  AND B.MISS_IN = 1 AND B.MISS_OUT = 1)
                );
            """, nativeQuery = true)
    List<AttendanceDailySummaryDtoInjection> findByDateBetweenWithMultiSelectAndDepartmentWhereUserIds(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("DEPARTMENT_ID") Long departmentId,
            @Param("LOGIN_ID") List<String> loginId,
            @Param("FILTER") String filter
    );

    @Query(
            value = """
                    WITH
                    -- ============================================================
                    -- Your existing query unchanged
                    -- ============================================================
                    DAILY_BASE AS (
                        SELECT
                            A."date", U.LOGIN_ID, U.ID AS USER_ID, D.NAME AS DepartmentName, U.INTERNAL_ID, U.FULL_NAME, U.PROFILE_PHOTO,
                            CAST((SELECT TO_CHAR(H.START_WORK_TIME::time + COALESCE(H.FLEX_MINUTES, 0) * INTERVAL '1 minute', 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS START_WORK_TIME,
                            CAST((SELECT TO_CHAR(CASE WHEN COALESCE(H.FLEX_MINUTES, 0) > 0 THEN LEAST(GREATEST(COALESCE((SELECT MIN(S.SCAN_TIME)::time FROM ATTENDANCE_SCANS S WHERE S.ATTENDANCE_ID = A.ID AND S.SCAN_STATUS = 0), H.START_WORK_TIME::time), H.START_WORK_TIME::time), H.START_WORK_TIME::time + H.FLEX_MINUTES * INTERVAL '1 minute') + (H.END_WORK_TIME::time - H.START_WORK_TIME::time) ELSE H.END_WORK_TIME::time END, 'HH24:MI') FROM SETING_HOURS H WHERE H.ID = A.seting_hours_id) AS TIME) AS END_WORK_TIME,
                            MIN(CASE WHEN A2.SCAN_STATUS = 0 THEN A2.SCAN_TIME END)::TIME AS CHECKIN,
                            MAX(CASE WHEN A2.SCAN_STATUS = 1 THEN A2.SCAN_TIME END)::TIME AS CHECKOUT,
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE) THEN 1 ELSE 0 END) AS IS_LEAVE,
                            (SELECT L.REASON FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE LIMIT 1) AS LEAVE_REASON,
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                                                       AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)
                                    OR (A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE = L.END_DATE)
                                    OR (A."date" = L.END_DATE   AND L.START_DATE  != L.END_DATE)
                                    OR (A."date" > L.START_DATE AND A."date" < L.END_DATE))
                            ) THEN 1 ELSE 0 END) AS IS_AM_LEAVE,
                            (CASE WHEN EXISTS (SELECT 1 FROM LEAVE L WHERE L.USER_ID = U.ID AND L.STATUS = 'ACCEPTED' AND A."date" BETWEEN L.START_DATE AND L.END_DATE
                                                                       AND ((A."date" = L.START_DATE AND L.START_SHIFT = 0 AND L.START_DATE != L.END_DATE)
                                    OR (A."date" = L.START_DATE AND L.START_SHIFT = 1)
                                    OR (A."date" = L.END_DATE   AND L.END_SHIFT   = 1 AND L.START_DATE != L.END_DATE)
                                    OR (A."date" = L.END_DATE   AND L.END_SHIFT   = 1 AND L.START_DATE  = L.END_DATE)
                                    OR (A."date" > L.START_DATE AND A."date" < L.END_DATE))
                            ) THEN 1 ELSE 0 END) AS IS_PM_LEAVE,
                            EXTRACT(DOW FROM A."date") AS DAY_IS,
                            (CASE WHEN (SELECT 1 FROM PUBLIC_HOLIDAYS WHERE DATE = TO_CHAR(A."date",'YYYY-MM-DD') AND ORG_ID = :ORG_ID LIMIT 1) = 1 THEN 1 ELSE 0 END) AS IS_HOLIDAY,
                            (CASE WHEN (SELECT 1 FROM ATT_EXCEPT t WHERE USER_ID = U.ID AND A."date" BETWEEN t.START_DATE AND t.END_DATE) = 1 THEN 1 ELSE 0 END) AS EXCLUDE_DATE,
                            (SELECT REASON FROM ATT_EXCEPT t WHERE USER_ID = U.ID AND A."date" BETWEEN t.START_DATE AND t.END_DATE) AS EXCLUDE_DATE_REASON,
                            EXTRACT(YEAR  FROM A."date") AS YR,
                            EXTRACT(MONTH FROM A."date") AS MO
                        FROM USERS U
                                 LEFT JOIN ATTENDANCES      A  ON U.ID = A.USER_ID
                                 LEFT JOIN ATTENDANCE_SCANS A2 ON A.ID = A2.ATTENDANCE_ID
                                 LEFT JOIN DEPARTMENT        D ON U.DEPARTMENT_ID = D.ID
                        WHERE A."date" BETWEEN :ST_DT AND :END_DT AND U.ORGANIZATION_ID = :ORG_ID
                          AND U.ACTIVE_STATUS = 'Y'
                          -- one employee, or the whole company when LOGIN_ID is null
                          AND (CAST(:LOGIN_ID AS VARCHAR) IS NULL OR U.LOGIN_ID = CAST(:LOGIN_ID AS VARCHAR))
                          -- only finished days: the check-out of today is not missed yet
                          AND A."date" < CURRENT_DATE
                          -- nothing before the employee started
                          AND (U.HIRED_DATE IS NULL OR A."date" >= U.HIRED_DATE)
                        GROUP BY U.LOGIN_ID, U.INTERNAL_ID, D.NAME, U.FULL_NAME, U.PROFILE_PHOTO,
                                 A."date", START_WORK_TIME, END_WORK_TIME, U.ID
                    ),
                    
                    -- ============================================================
                    -- Flags layer (your existing middle layer logic)
                    -- ============================================================
                    FLAGGED AS (
                        SELECT *,
                               CASE WHEN IS_AM_LEAVE = 1 THEN NULL ELSE CHECKIN  END AS CHK_IN,
                               CASE WHEN IS_PM_LEAVE = 1 THEN NULL ELSE CHECKOUT END AS CHK_OUT,
                               CASE WHEN CHECKIN IS NOT NULL AND CHECKIN > START_WORK_TIME + make_interval(mins => CAST(:GRACE_MIN AS INTEGER))
                                   AND CHECKIN <= GREATEST('12:00:00'::time, START_WORK_TIME) AND DAY_IS NOT IN (0,6)
                                   AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0
                                        THEN 1 ELSE 0 END AS LATE_IN,
                               CASE WHEN (CHECKIN IS NULL OR CHECKIN > GREATEST('12:00:00'::time, START_WORK_TIME))
                                   AND DAY_IS NOT IN (0,6)
                                   AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_AM_LEAVE = 0
                                        THEN 1 ELSE 0 END AS MISS_IN,
                               CASE WHEN CHECKOUT IS NOT NULL AND CHECKOUT > '13:00:00'
                                   AND CHECKOUT < END_WORK_TIME AND DAY_IS NOT IN (0,6)
                                   AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0
                                        THEN 1 ELSE 0 END AS EARLY_OUT,
                               CASE WHEN (CHECKOUT IS NULL OR CHECKOUT < '13:00:00')
                                   AND DAY_IS NOT IN (0,6)
                                   AND IS_HOLIDAY = 0 AND EXCLUDE_DATE = 0 AND IS_PM_LEAVE = 0
                                        THEN 1 ELSE 0 END AS MISS_OUT,
                               CASE WHEN CHECKIN <= START_WORK_TIME + make_interval(mins => CAST(:GRACE_MIN AS INTEGER))
                                   OR CHECKIN > GREATEST('12:00:00'::time, START_WORK_TIME) OR DAY_IS IN (0,6)
                                   OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_AM_LEAVE = 1
                                        THEN '00:00:00'
                                    ELSE (CHECKIN::TIME - START_WORK_TIME::TIME)::TEXT
                                   END AS LATE_TIME,
                               CASE WHEN (CHECKOUT >= END_WORK_TIME OR CHECKOUT < '13:00:00')
                                   OR DAY_IS IN (0,6) OR IS_HOLIDAY = 1 OR EXCLUDE_DATE = 1 OR IS_PM_LEAVE = 1
                                        THEN '00:00:00'
                                    ELSE (END_WORK_TIME::TIME - CHECKOUT::TIME)::TEXT
                                   END AS EARLY_OUT_TIME
                        FROM DAILY_BASE
                    ),
                    
                    -- ============================================================
                    -- Monthly counts per employee (threshold resets each month)
                    -- ============================================================
                    MONTHLY_COUNTS AS (
                        SELECT
                            LOGIN_ID, USER_ID, INTERNAL_ID, DepartmentName, FULL_NAME, PROFILE_PHOTO, YR, MO,
                    
                            -- Late < 15min (grace > 1min already handled by LATE_IN flag)
                            SUM(CASE WHEN LATE_IN = 1
                                AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) < 15
                                         THEN 1 ELSE 0 END) AS CNT_LT15,
                    
                            -- Late 15min–1h
                            SUM(CASE WHEN LATE_IN = 1
                                AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) >= 15
                                AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) <= 60
                                         THEN 1 ELSE 0 END) AS CNT_15TO60,
                    
                            -- Late > 1h
                            SUM(CASE WHEN LATE_IN = 1
                                AND (EXTRACT(EPOCH FROM LATE_TIME::interval) / 60) > 60
                                         THEN 1 ELSE 0 END) AS CNT_GT60,
                    
                            -- Miss In only (checkout exists)
                            SUM(CASE WHEN MISS_IN = 1 AND MISS_OUT = 0 THEN 1 ELSE 0 END) AS CNT_MISS_IN,
                    
                            -- Miss Out only (checkin exists)
                            SUM(CASE WHEN MISS_OUT = 1 AND MISS_IN = 0 THEN 1 ELSE 0 END) AS CNT_MISS_OUT,
                    
                            -- Miss Both
                            SUM(CASE WHEN MISS_IN = 1 AND MISS_OUT = 1 THEN 1 ELSE 0 END) AS CNT_MISS_BOTH
                    
                        FROM FLAGGED
                        GROUP BY LOGIN_ID, USER_ID, INTERNAL_ID, DepartmentName, FULL_NAME, PROFILE_PHOTO, YR, MO
                    ),
                    
                    -- ============================================================
                    -- Penalty per month
                    -- ============================================================
                    MONTHLY_PENALTY AS (
                        SELECT
                            LOGIN_ID, USER_ID, INTERNAL_ID, DepartmentName, FULL_NAME, PROFILE_PHOTO, YR, MO,
                            FLOOR(CNT_LT15   / CAST(:LT15_COUNT AS NUMERIC)) * CAST(:LT15_DAYS AS NUMERIC)  AS AL_LT15,
                            FLOOR(CNT_15TO60 / CAST(:MID_COUNT AS NUMERIC)) * CAST(:MID_DAYS AS NUMERIC)  AS AL_15TO60,
                            CNT_GT60                * CAST(:GT60_DAYS AS NUMERIC)   AS AL_GT60,
                            CNT_MISS_IN             * CAST(:MISS_IN_DAYS AS NUMERIC)   AS AL_MISS_IN,
                            CNT_MISS_OUT            * CAST(:MISS_OUT_DAYS AS NUMERIC)   AS AL_MISS_OUT,
                            CNT_MISS_BOTH           * CAST(:MISS_BOTH_DAYS AS NUMERIC)   AS AL_MISS_BOTH
                        FROM MONTHLY_COUNTS
                    )
                    
                    -- ============================================================
                    -- FINAL: LOGIN_ID, INTERNAL_ID, YEAR, PENALTY
                    -- ============================================================
                    SELECT
                        LOGIN_ID,
                        USER_ID,
                        INTERNAL_ID,
                        DepartmentName,
                        FULL_NAME,
                        PROFILE_PHOTO,
                        YR AS YEAR,
                        ROUND(
                                SUM(AL_LT15)
                                    + SUM(AL_15TO60)
                                    + SUM(AL_GT60)
                                    + SUM(AL_MISS_IN)
                                    + SUM(AL_MISS_OUT)
                                    + SUM(AL_MISS_BOTH)
                            , 2)                    AS PENALTY
                    FROM MONTHLY_PENALTY
                    GROUP BY LOGIN_ID, USER_ID, INTERNAL_ID, DepartmentName, FULL_NAME, PROFILE_PHOTO, YR
                    ORDER BY DepartmentName, INTERNAL_ID;
                    """,nativeQuery = true
    )
     List<AttendancePenaltyProjection> getAttendancesByDate(
            @Param("ST_DT") LocalDate startDate,
            @Param("END_DT") LocalDate endDate,
            @Param("ORG_ID") String orgId,
            @Param("LOGIN_ID") String loginId,
            @Param("GRACE_MIN") int graceMinutes,
            @Param("LT15_COUNT") double lateMinorCount,
            @Param("LT15_DAYS") double lateMinorDays,
            @Param("MID_COUNT") double lateMidCount,
            @Param("MID_DAYS") double lateMidDays,
            @Param("GT60_DAYS") double lateMajorDays,
            @Param("MISS_IN_DAYS") double missInDays,
            @Param("MISS_OUT_DAYS") double missOutDays,
            @Param("MISS_BOTH_DAYS") double missBothDays
    );

}