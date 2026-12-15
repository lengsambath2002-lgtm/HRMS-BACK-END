package com.lsb.hrms.board;

import com.lsb.hrms.board.service.BoardNotifier;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.notification.model.UserNotification;
import com.lsb.hrms.notification.model.UserNotificationReceiver;
import com.lsb.hrms.notification.repository.NotificationRepository;
import com.lsb.hrms.notification.repository.UserNotificationReceiverRepository;
import com.lsb.hrms.notification.repository.UserNotificationRepository;
import com.lsb.hrms.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BoardNotifierTest {

    private static User user(long id) {
        User u = new User();
        u.setId(id);
        return u;
    }

    @Test
    @SuppressWarnings("unchecked")
    void oneNotificationWithAReceiverPerPerson() {
        UserNotificationRepository notes = mock(UserNotificationRepository.class);
        UserNotificationReceiverRepository receivers = mock(UserNotificationReceiverRepository.class);
        NotificationRepository devices = mock(NotificationRepository.class);
        ObjectProvider<NotificationService> push = mock(ObjectProvider.class);
        BoardNotifier n = new BoardNotifier(notes, receivers, devices, push);

        User a = user(1), b = user(2);
        int sent = n.send(BoardNotifier.MUST_READ, 42L, a, List.of(a, b, b), "Must read: Policy", "x".repeat(400));

        assertEquals(2, sent, "duplicates are dropped");
        ArgumentCaptor<UserNotification> note = ArgumentCaptor.forClass(UserNotification.class);
        verify(notes).save(note.capture());
        assertEquals(BoardNotifier.MUST_READ, note.getValue().getType());
        assertEquals(42L, note.getValue().getRequestId());
        assertTrue(note.getValue().getContent().length() <= 160, "fits the 255-character column");
        ArgumentCaptor<List<UserNotificationReceiver>> rows = ArgumentCaptor.forClass(List.class);
        verify(receivers).saveAll(rows.capture());
        assertEquals(2, rows.getValue().size());
        assertFalse(rows.getValue().get(0).getIsRead());
    }

    @Test
    void nobodyToTellSavesNothing() {
        UserNotificationRepository notes = mock(UserNotificationRepository.class);
        BoardNotifier n = new BoardNotifier(notes, mock(UserNotificationReceiverRepository.class),
                mock(NotificationRepository.class), null);
        assertEquals(0, n.send(BoardNotifier.POST, 1L, user(1), List.of(), "t", "b"));
        verifyNoInteractions(notes);
    }
}
