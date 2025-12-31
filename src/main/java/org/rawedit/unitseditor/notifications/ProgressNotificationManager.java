package org.rawedit.unitseditor.notifications;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

public class ProgressNotificationManager {
    private static final ProgressNotificationManager instance = new ProgressNotificationManager();
    private final ObservableList<ProgressNotification> notifications =
            FXCollections.observableArrayList();

    private ProgressNotificationManager() {
    }

    public static ProgressNotificationManager getInstance() {
        return instance;
    }

    public ProgressNotification createNotification(String id, String title) {
        ProgressNotification notification = new ProgressNotification(id, title);
        notifications.add(notification);
        return notification;
    }

    public void removeNotification(String id) {
        if (!notifications.isEmpty())
            notifications.removeIf(n -> n.getId().equals(id));
    }

    public ProgressNotification getNotification(String id) {
        return notifications.stream()
                .filter(n -> n.getId().equals(id))
                .findFirst()
                .orElse(null);
    }

    public ObservableList<ProgressNotification> getNotifications() {
        return notifications;
    }

    public boolean hasActiveNotifications() {
        return notifications.stream().anyMatch(n -> !n.isCompleted());
    }
}
