package org.rawedit.unitseditor.notifications;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.time.Instant;
import java.util.UUID;

/**
 * Represents a single notification with title, message, optional actions and auto-close duration.
 *
 * <p>Usage:</p>
 * <pre>{@code
 * Notification n = new Notification("Save failed", "Could not write to disk.")
 *         .addAction("Retry", () -> save())
 *         .addAction("Open Logs", () -> openLogs())
 *         .duration(5000);
 * NotificationManager.getInstance().show(n);
 * }</pre>
 */
public class Notification {

    /**
     * Default auto-close duration in milliseconds.
     */
    public static final long DEFAULT_DURATION_MS = 3000;

    private final String id;
    private final StringProperty title = new SimpleStringProperty();
    private final StringProperty message = new SimpleStringProperty();
    private final ObservableList<NotificationAction> actions = FXCollections.observableArrayList();
    private final Instant createdAt;

    /**
     * Auto-close duration in ms. ≤ 0 means never auto-close.
     */
    private long durationMs = DEFAULT_DURATION_MS;

    public Notification(String title, String message) {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
        this.title.set(title);
        this.message.set(message);
    }

    /**
     * Adds a clickable action link to this notification.
     *
     * @param label   text shown as a hyperlink
     * @param handler runnable invoked when the link is clicked
     */
    public Notification addAction(String label, Runnable handler) {
        actions.add(new NotificationAction(label, handler));
        return this;
    }

    /**
     * Overrides the auto-close duration.
     *
     * @param ms duration in milliseconds; use {@code 0} or negative to disable auto-close
     */
    public Notification duration(long ms) {
        this.durationMs = ms;
        return this;
    }

    /**
     * Disables auto-close – notification stays until dismissed manually.
     */
    public Notification persistent() {
        this.durationMs = 0;
        return this;
    }

    // ──────────
    // Getters ──
    // ──────────

    public String getId() {
        return id;
    }

    public StringProperty titleProperty() {
        return title;
    }

    public String getTitle() {
        return title.get();
    }

    public StringProperty messageProperty() {
        return message;
    }

    public String getMessage() {
        return message.get();
    }

    public ObservableList<NotificationAction> getActions() {
        return actions;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    // ──────────────
    // Inner Class ──
    // ──────────────

    public record NotificationAction(String label, Runnable handler) {
    }
}