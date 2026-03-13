package org.rawedit.unitseditor.components;

import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ResourceBundle;

/**
 * Sidebar panel showing the full notification history (newest first).
 *
 * <p>Each entry has a close (×) button for permanent removal and a "Clear All" button
 * at the top clears the entire history.</p>
 *
 * <p>Create via {@link NotificationManager#getSideBarItem()} and register it as a
 * {@link org.rawedit.unitseditor.editor.SidebarItem}.</p>
 */
public class NotificationHistory extends VBox {

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    @FXML
    private Button clearAllButton;
    @FXML
    private VBox historyContainer;
    @FXML
    private Label emptyLabel;

    public NotificationHistory() {
        loadFXML();
        observeHistory();
        rebuildList();
    }

    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource(
                        "org/rawedit/unitseditor/components/notification_history.fxml")
        );
        loader.setResources(ResourceBundle.getBundle(
                "org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader()));
        loader.setController(this);
        try {
            VBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            setSpacing(root.getSpacing());
            VBox.setVgrow(this, Priority.ALWAYS);
            setStyle("-fx-background-radius: 12px");
        } catch (IOException e) {
            throw new RuntimeException("Failed to load notification_history.fxml", e);
        }
    }

    @FXML
    private void initialize() {
        clearAllButton.setOnAction(e -> NotificationManager.getInstance().clearAll());
    }

    private void observeHistory() {
        NotificationManager.getInstance().getHistory()
                .addListener((ListChangeListener<Notification>) c -> rebuildList());
    }

    private void rebuildList() {
        historyContainer.getChildren().clear();
        var history = NotificationManager.getInstance().getHistory();

        emptyLabel.setVisible(history.isEmpty());
        emptyLabel.setManaged(history.isEmpty());

        for (Notification n : history) {
            historyContainer.getChildren().add(buildHistoryRow(n));
        }
    }

    private VBox buildHistoryRow(Notification n) {
        VBox row = new VBox(4);
        row.getStyleClass().add("history-row");

        // Header: title + time + dismiss button
        HBox header = new HBox(6);
        header.getStyleClass().add("history-row-header");

        Label title = new Label(n.getTitle());
        title.getStyleClass().add("history-row-title");
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);

        Label time = new Label(TIME_FMT.format(n.getCreatedAt()));
        time.getStyleClass().add("history-row-time");

        Button removeBtn = new Button("✕");
        removeBtn.setPrefSize(24, 24);
        removeBtn.getStyleClass().addAll("history-row-close");
        removeBtn.setOnAction(e -> NotificationManager.getInstance().remove(n));

        header.getChildren().addAll(title, time, removeBtn);

        // Message
        Label message = new Label(n.getMessage());
        message.getStyleClass().add("history-row-message");
        message.setWrapText(true);
        message.setPrefWidth(historyContainer.getWidth());
        // Listen to changes
        historyContainer.widthProperty().addListener(obs -> message.setPrefWidth(historyContainer.getWidth()));

        row.getChildren().addAll(header, message);

        // Actions
        if (!n.getActions().isEmpty()) {
            HBox actions = new HBox(10);
            actions.getStyleClass().add("history-row-actions");
            for (Notification.NotificationAction action : n.getActions()) {
                Hyperlink link = new Hyperlink(action.label());
                link.getStyleClass().add("notification-action");
                link.setOnAction(e -> action.handler().run());
                actions.getChildren().add(link);
            }
            row.getChildren().add(actions);
        }

        return row;
    }
}