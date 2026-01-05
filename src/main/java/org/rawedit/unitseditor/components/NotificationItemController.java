package org.rawedit.unitseditor.components;

import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.settings.Language;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Controller for a single notification item in the list.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public class NotificationItemController {
    @FXML
    private Label itemTitle;
    @FXML
    private Label itemMessage;
    @FXML
    private ProgressBar itemProgress;
    @FXML
    private Label progressLabel;

    private ProgressNotification notification;

    /**
     * Sets the notification to display.
     */
    public void setNotification(ProgressNotification notification) {
        this.notification = notification;
    }

    /**
     * Initializes the item after FXML loading.
     */
    public void initialize() {
        if (notification == null) {
            return;
        }
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());

        // Bind title
        itemTitle.textProperty().bind(notification.titleProperty());

        // Bind message
        itemMessage.textProperty().bind(notification.messageProperty());

        // Bind progress bar
        itemProgress.progressProperty().bind(notification.progressProperty());

        // Bind progress label with formatted percentage
        progressLabel.textProperty().bind(
                Bindings.createStringBinding(
                        () -> notification.isIndeterminate() ? bundle.getString("notification_center.processing") :
                                String.format("%.0f%%", notification.getProgress() * 100),
                        notification.progressProperty()
                )
        );
    }
}

