package com.lsb.hrms.board.service;

import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.notification.dto.NotificationRequest;
import com.lsb.hrms.notification.model.NotificationModel;
import com.lsb.hrms.notification.model.UserNotification;
import com.lsb.hrms.notification.model.UserNotificationReceiver;
import com.lsb.hrms.notification.repository.NotificationRepository;
import com.lsb.hrms.notification.repository.UserNotificationReceiverRepository;
import com.lsb.hrms.notification.repository.UserNotificationRepository;
import com.lsb.hrms.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Board notifications: one bell notification (type BOARD_POST, BOARD_MUST_READ or BOARD_REMINDER, requestId = the
 * post's id) for the given people, and a phone push to their devices once the post is saved. Pushes run in the
 * background and a failed push never fails the post.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BoardNotifier {

    public static final String POST = "BOARD_POST";
    public static final String MUST_READ = "BOARD_MUST_READ";
    public static final String REMINDER = "BOARD_REMINDER";
    private static final int MAX_BODY = 160;

    private final UserNotificationRepository notifications;
    private final UserNotificationReceiverRepository receivers;
    private final NotificationRepository devices;
    private final ObjectProvider<NotificationService> push;

    /** Returns how many people were notified. */
    public int send(String type, Long postId, User sender, Collection<User> to, String title, String body) {
        List<User> people = to.stream().filter(Objects::nonNull).distinct().toList();
        if (people.isEmpty()) return 0;
        String text = shorten(body);
        LocalDateTime now = LocalDateTime.now();

        UserNotification n = new UserNotification();
        n.setType(type);
        n.setTitle(shorten(title));
        n.setContent(text);
        n.setStatus("BOARD");
        n.setSender(sender);
        n.setRequestId(postId);
        n.setStartDate(LocalDate.now());
        n.setEndDate(LocalDate.now());
        n.setCreatedDate(now);
        notifications.save(n);
        List<UserNotificationReceiver> rows = new ArrayList<>();
        for (User u : people) {
            UserNotificationReceiver r = new UserNotificationReceiver();
            r.setNotification(n);
            r.setReceiver(u);
            r.setStatus("BOARD");
            r.setIsRead(false);
            r.setCreatedDate(now);
            rows.add(r);
        }
        receivers.saveAll(rows);

        List<Long> ids = people.stream().map(User::getId).toList();
        Runnable phone = () -> CompletableFuture.runAsync(() -> pushToPhones(ids, n.getTitle(), text));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    phone.run();
                }
            });
        } else {
            phone.run();
        }
        return people.size();
    }

    private void pushToPhones(List<Long> userIds, String title, String body) {
        try {
            List<String> tokens = devices.findByUserIdIn(userIds).stream()
                    .map(NotificationModel::getDeviceToken)
                    .filter(t -> t != null && !t.isBlank())
                    .distinct().toList();
            // FCM takes at most 500 tokens per call
            for (int i = 0; i < tokens.size(); i += 500) {
                NotificationRequest req = new NotificationRequest();
                req.setTitle(title);
                req.setBody(body);
                req.setToken(tokens.subList(i, Math.min(tokens.size(), i + 500)));
                push.getObject().pushNotification(req);
            }
        } catch (Exception e) {
            log.debug("Board push failed: {}", e.getMessage());
        }
    }

    private static String shorten(String s) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() <= MAX_BODY ? t : t.substring(0, MAX_BODY - 1) + "…";
    }
}
