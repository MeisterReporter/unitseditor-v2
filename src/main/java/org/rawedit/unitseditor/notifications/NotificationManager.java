package org.rawedit.unitseditor.notifications;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import org.rawedit.unitseditor.components.NotificationCenter;
import org.rawedit.unitseditor.components.NotificationHistory;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.editor.SidebarItem;

/**
 * Singleton manager for the notification system.
 *
 * <p>Decoupled from the UI – call {@link #show(Notification)} from any thread.
 * The {@link NotificationCenter} observes this manager and handles rendering.</p>
 *
 * <p>Usage:</p>
 * <pre>{@code
 * NotificationManager.getInstance().show(
 *     new Notification("Done", "File saved successfully.")
 * );
 * }</pre>
 */
public class NotificationManager {

    private static NotificationManager instance;

    /**
     * Full history – never auto-removed, only removed via clearAll() or manual dismiss.
     */
    private final ObservableList<Notification> history = FXCollections.observableArrayList();

    /**
     * Currently visible (animating in or shown) notifications.
     */
    private final ObservableList<Notification> active = FXCollections.observableArrayList();

    private SidebarItem sideBarItem;

    private NotificationCenter notificationCenter;

    private NotificationManager() {
    }

    public static NotificationManager getInstance() {
        if (instance == null) {
            instance = new NotificationManager();
            // ───────────────
            // Sidebar Item ──
            // ───────────────
            ToggleButton button = new ToggleButton();
            button.getStyleClass().add("icon-button");
            button.setStyle("-fx-padding: 4px");
            button.setTooltip(new Tooltip(java.util.ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                    java.util.Locale.getDefault(), NotificationManager.class.getClassLoader())
                    .getString("notification_history.title")));
            SvgImageView bellIcon = new SvgImageView();
            bellIcon.setFitWidth(18);
            bellIcon.setFitHeight(18);
            bellIcon.setPath("/org/rawedit/unitseditor/assets/icons/notifications.svg");
            button.setGraphic(bellIcon);
            NotificationHistory panel = new NotificationHistory();
            instance.sideBarItem = new SidebarItem(button, panel, SidebarItem.RIGHT);
            // ──────────────────────
            // Notification Center ──
            // ──────────────────────
            instance.notificationCenter = new NotificationCenter();
        }
        return instance;
    }

    /**
     * Shows a notification. Safe to call from any thread.
     */
    public void show(Notification notification) {
        Platform.runLater(() -> {
            history.addFirst(notification); // newest first
            active.add(notification);
        });
    }

    /**
     * Removes a notification from the active overlay (called by the UI after dismiss animation). The notification
     * remains in {@link #getHistory()}.
     */
    public void dismiss(Notification notification) {
        Platform.runLater(() -> active.remove(notification));
    }

    /**
     * Permanently removes a notification from history and active list.
     */
    public void remove(Notification notification) {
        Platform.runLater(() -> {
            history.remove(notification);
            active.remove(notification);
        });
    }

    /**
     * Clears the entire notification history. Active notifications are also dismissed.
     */
    public void clearAll() {
        Platform.runLater(() -> {
            history.clear();
            active.clear();
        });
    }

    /**
     * Full notification history, newest first. Bind the sidebar list to this.
     */
    public ObservableList<Notification> getHistory() {
        return history;
    }

    /**
     * Currently visible notifications – observed by {@link NotificationCenter}.
     */
    public ObservableList<Notification> getActive() {
        return active;
    }

    public SidebarItem getSideBarItem() {
        return sideBarItem;
    }

    public NotificationCenter getNotificationCenter() {
        return notificationCenter;
    }
}