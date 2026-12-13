package com.kosign.bizweb_lms.attendance.service;

import com.kosign.bizweb_lms.notification.dto.NotificationRequest;
import com.kosign.bizweb_lms.attendance.model.Attendance;
import com.kosign.bizweb_lms.schedule.model.HourSet;
import com.kosign.bizweb_lms.notification.model.NotificationModel;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.notification.model.UserNotification;
import com.kosign.bizweb_lms.notification.model.UserNotificationReceiver;
import com.kosign.bizweb_lms.attendance.model.ScanStatus;
import com.kosign.bizweb_lms.attendance.repository.AttendanceRepository;
import com.kosign.bizweb_lms.notification.repository.NotificationRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationRepository;
import com.kosign.bizweb_lms.notification.repository.UserNotificationReceiverRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.notification.service.NotificationService;
import com.kosign.bizweb_lms.policy.service.CompanyRuleService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Check-in / check-out reminders. Every 5 minutes, on working days (not Saturday/Sunday, a public holiday,
 * an attendance exception or approved leave, the same days the attendance report skips):
 * - REMINDER_CHECK_IN: no check-in yet, `attendance.remindCheckInMinutes` after the start (+ flexible window);
 * - REMINDER_CHECK_OUT: checked in but not out, `attendance.remindCheckOutMinutes` after the end.
 * Each is sent at most once per person per day, to the in-app list and to their phone if registered.
 */
@Service
@RequiredArgsConstructor
public class AttendanceReminderService {
    public static final String CHECK_IN = "REMINDER_CHECK_IN";
    public static final String CHECK_OUT = "REMINDER_CHECK_OUT";
    private static final Logger log = LoggerFactory.getLogger(AttendanceReminderService.class);

    private final OrganizationRepository organizations;
    private final UserRepository users;
    private final AttendanceRepository attendances;
    private final UserNotificationRepository notifications;
    private final UserNotificationReceiverRepository receivers;
    private final NotificationRepository devices;
    private final JdbcTemplate jdbc;
    private final ObjectProvider<CompanyRuleService> rules;
    private final ObjectProvider<NotificationService> push;

    @Scheduled(cron = "0 */5 * * * *")
    @Transactional // attendance scans load lazily
    public void run() {
        try {
            runAt(LocalDateTime.now());
        } catch (Exception e) {
            log.warn("Attendance reminders failed: {}", e.getMessage());
        }
    }

    /** One pass at the given moment; returns how many reminders were sent. */
    @Transactional
    public int runAt(LocalDateTime now) {
        return runAt(now, null);
    }

    /** As above, for one company only when `onlyOrgId` is given. */
    @Transactional
    public int runAt(LocalDateTime now, String onlyOrgId) {
        LocalDate today = now.toLocalDate();
        if (today.getDayOfWeek() == DayOfWeek.SATURDAY || today.getDayOfWeek() == DayOfWeek.SUNDAY) return 0;
        int sent = 0;
        for (Organization org : organizations.findAll()) {
            String orgId = org.getId();
            if (onlyOrgId != null && !onlyOrgId.equals(orgId)) continue;
            if (isHoliday(orgId, today)) continue;
            long inAfter = Math.round(rules.getObject().num(orgId, "attendance", "remindCheckInMinutes"));
            long outAfter = Math.round(rules.getObject().num(orgId, "attendance", "remindCheckOutMinutes"));
            if (inAfter <= 0 && outAfter <= 0) continue;
            for (User u : users.findByOrganization_IdOrderByIdDesc(orgId)) {
                if ("N".equalsIgnoreCase(u.getActiveStatus())) continue;
                HourSet hs = u.getDefault_work_hour();
                LocalTime start = time(hs == null ? null : hs.getStartWorkTime());
                LocalTime end = time(hs == null ? null : hs.getEndWorkTime());
                if (start == null || end == null) continue;
                if (hs.getFlexMinutes() != null) start = start.plusMinutes(hs.getFlexMinutes());
                LocalTime t = now.toLocalTime();
                boolean dueIn = inAfter > 0 && !t.isBefore(start.plusMinutes(inAfter)) && t.isBefore(end);
                boolean dueOut = outAfter > 0 && !t.isBefore(end.plusMinutes(outAfter)) && t.isBefore(LocalTime.of(23, 30));
                if (!dueIn && !dueOut) continue;
                if (isOff(u.getId(), today)) continue;

                Optional<Attendance> att = attendances.findByUserAndDate(u, today);
                boolean checkedIn = att.map(a -> a.getScans().stream().anyMatch(s -> s.getScanStatus() == ScanStatus.CHECK_IN)).orElse(false);
                boolean open = att.map(a -> !a.getScans().isEmpty()
                        && a.getScans().get(a.getScans().size() - 1).getScanStatus() == ScanStatus.CHECK_IN).orElse(false);

                if (dueIn && !checkedIn && !alreadySent(u.getId(), CHECK_IN, today)) {
                    send(u, CHECK_IN, "Time to check in",
                            "You have not checked in yet today. Your day started at " + hhmm(start) + ".", today);
                    sent++;
                } else if (dueOut && open && !alreadySent(u.getId(), CHECK_OUT, today)) {
                    send(u, CHECK_OUT, "Don't forget to check out",
                            "You are still checked in. Your day ended at " + hhmm(end) + ".", today);
                    sent++;
                }
            }
        }
        if (sent > 0) log.info("Sent {} attendance reminder(s)", sent);
        return sent;
    }

    private void send(User u, String type, String title, String body, LocalDate day) {
        UserNotification n = new UserNotification();
        n.setType(type);
        n.setTitle(title);
        n.setContent(body);
        n.setStatus("REMINDER");
        n.setSender(u);
        n.setRequestId(u.getId());
        n.setStartDate(day);
        n.setEndDate(day);
        n.setCreatedDate(LocalDateTime.now());
        notifications.save(n);
        UserNotificationReceiver r = new UserNotificationReceiver();
        r.setNotification(n);
        r.setReceiver(u);
        r.setStatus("REMINDER");
        r.setIsRead(false);
        r.setCreatedDate(LocalDateTime.now());
        receivers.save(r);

        List<String> tokens = devices.findByUserId(u.getId()).stream()
                .map(NotificationModel::getDeviceToken).filter(Objects::nonNull).distinct().toList();
        if (tokens.isEmpty()) return;
        try {
            NotificationRequest req = new NotificationRequest();
            req.setTitle(title);
            req.setBody(body);
            req.setToken(tokens);
            push.getObject().pushNotification(req);
        } catch (Exception e) {
            // the in-app reminder is saved either way
            log.debug("Reminder push to user {} failed: {}", u.getId(), e.getMessage());
        }
    }

    private boolean alreadySent(Long userId, String type, LocalDate day) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM user_notification WHERE type = ? AND start_date = ? AND request_id = ?",
                Integer.class, type, day, userId);
        return n != null && n > 0;
    }

    private boolean isHoliday(String orgId, LocalDate day) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM public_holidays WHERE date = ? AND org_id = ?",
                Integer.class, day.toString(), orgId);
        return n != null && n > 0;
    }

    /** Approved leave or an attendance exception covering the day. */
    private boolean isOff(Long userId, LocalDate day) {
        Integer n = jdbc.queryForObject(
                "SELECT (SELECT COUNT(*) FROM leave WHERE user_id = ? AND status = 'ACCEPTED' AND ? BETWEEN start_date AND end_date)"
                        + " + (SELECT COUNT(*) FROM att_except WHERE user_id = ? AND ? BETWEEN start_date AND end_date)",
                Integer.class, userId, day, userId, day);
        return n != null && n > 0;
    }

    private static LocalTime time(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalTime.parse(s.length() == 5 ? s + ":00" : s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String hhmm(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }
}
