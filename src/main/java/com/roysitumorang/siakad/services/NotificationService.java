package com.roysitumorang.siakad.services;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.CurrentUser;
import com.roysitumorang.siakad.models.Notification;
import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.NotificationRepository;
import com.roysitumorang.siakad.repositories.SqlSession;
import java.util.UUID;

/** Warnings for the staff. Rules: docs/specs/16-notifications.md. */
public final class NotificationService {
    private final Database database;
    private final NotificationRepository notificationRepository;
    private final CampusClock clock;

    public NotificationService(
            Database database, NotificationRepository notificationRepository, CampusClock clock) {
        this.database = database;
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    public Page<Notification> findNotifications(CurrentUser currentUser, boolean onlyUnread, PageRequest page) {
        return notificationRepository.findNotifications(database, currentUser.role(), onlyUnread, page);
    }

    public void notifyOnce(SqlSession session, Notification.Input input) {
        notificationRepository.insertOnce(session, input, clock.now());
    }

    public void markRead(UUID id, CurrentUser currentUser) {
        if (!notificationRepository.markRead(database, id, currentUser, clock.now())) {
            throw ApplicationException.notFound("notification");
        }
    }
}
