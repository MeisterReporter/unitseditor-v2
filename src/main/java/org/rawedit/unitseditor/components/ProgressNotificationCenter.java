package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.util.List;
import java.util.ResourceBundle;

/**
 * A JavaFX component for displaying active progress notifications. Displays the primary notification with title and
 * progress bar. Click to open a popup with all notifications in a resizable list view.
 *
 * @author Meister Reporter
 * @version 1.0
 */
public class ProgressNotificationCenter extends HBox {

    @FXML
    private Label titleLabel;
    @FXML
    private ProgressBar progressBar;

    private final ProgressNotificationManager manager;
    private Stage popupStage;

    public ProgressNotificationCenter() {
        this.manager = ProgressNotificationManager.getInstance();

        loadFXML();
        initializeComponent();
    }

    /**
     * Loads the main component FXML.
     */
    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource(
                        "org/rawedit/unitseditor/components/progress_notification_center.fxml"
                )
        );
        // loader.setRoot(this);
        loader.setResources(ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader()));
        loader.setController(this);

        try {
            HBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            setSpacing(8);
            setAlignment(Pos.CENTER_LEFT);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load ProgressNotificationCenter.fxml", e);
        }
    }

    /**
     * Initializes the component after FXML loading.
     */
    private void initializeComponent() {
        // Setup main container styling and behavior
        setCursor(javafx.scene.Cursor.HAND);

        // Setup popup stage
        popupStage = createPopupStage();
        popupStage.getScene().setFill(Color.TRANSPARENT);

        // Setup event handler
        setOnMouseClicked(event -> showNotificationPopup());

        // Listen to notifications list changes
        manager.getNotifications().addListener((ListChangeListener<ProgressNotification>) change -> {
            Platform.runLater(ProgressNotificationCenter.this::updateDisplay);
        });

        // Initial update
        updateDisplay();
    }

    /**
     * Updates the main display with the first active notification.
     */
    private void updateDisplay() {
        var activeNotifications = manager.getNotifications().stream()
                .filter(n -> !n.isCompleted())
                .toList();

        // Without a task there is nothing to show
        setVisible(!activeNotifications.isEmpty());
        if (activeNotifications.isEmpty()) {
            titleLabel.textProperty().unbind();
            titleLabel.setText(""); // Empty
            progressBar.progressProperty().unbind();
            progressBar.setProgress(0);
            progressBar.setDisable(false);
        } else {
            ProgressNotification primary = activeNotifications.getFirst();
            titleLabel.textProperty().bind(primary.titleProperty());
            progressBar.progressProperty().bind(primary.progressProperty());
            progressBar.setDisable(false);
        }
    }

    /**
     * Creates the popup stage with all notifications.
     */
    private Stage createPopupStage() {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.setWidth(450);

        try {
            // Load popup FXML
            FXMLLoader loader = new FXMLLoader(
                    getClass().getClassLoader().getResource(
                            "org/rawedit/unitseditor/components/progress_notification_popup.fxml"
                    )
            );
            loader.setResources(ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                    Language.getLocale(), getClass().getClassLoader()));
            VBox popupRoot = loader.load();
            VBox listContainer = getListContainer(popupRoot);

            // Wire close button
            Button closeButton = (Button) popupRoot.getChildren().stream()
                    .filter(node -> node instanceof HBox)
                    .flatMap(node -> ((HBox) node).getChildren().stream())
                    .filter(node -> node instanceof Button)
                    .findFirst()
                    .orElse(null);

            if (closeButton != null) {
                closeButton.setOnAction(event -> stage.hide());
            }

            // Initial population of list
            updateNotificationList(listContainer);

            // Listen for changes
            manager.getNotifications().addListener((ListChangeListener<ProgressNotification>) change ->
                    Platform.runLater(() -> updateNotificationList(listContainer))
            );

            Scene scene = new Scene(popupRoot);
            stage.setScene(scene);

            // Make window resizable by dragging from the bottom
            ResizeHandler resizeHandler = new ResizeHandler(stage, popupRoot, 10, 50, 300, 150, 800, 600);
            resizeHandler.install();

            return stage;
        } catch (IOException e) {
            throw new RuntimeException("Failed to load popup FXML", e);
        }
    }

    /**
     * Extracts the list container from the loaded popup root.
     */
    private VBox getListContainer(VBox popupRoot) {
        return (VBox) popupRoot.getChildren().stream()
                .filter(node -> node instanceof ScrollPane)
                .map(node -> ((ScrollPane) node).getContent())
                .findFirst()
                .orElseThrow(() -> new RuntimeException("List container not found in popup"));
    }

    /**
     * Updates the notification list container with current notifications.
     */
    private void updateNotificationList(VBox listContainer) {
        listContainer.getChildren().clear();
        List.copyOf(manager.getNotifications()).forEach(notification ->
                listContainer.getChildren().add(createNotificationItem(notification))
        );
    }

    /**
     * Creates a single notification item for the list.
     */
    private VBox createNotificationItem(ProgressNotification notification) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getClassLoader().getResource(
                            "org/rawedit/unitseditor/components/progress_notification_item.fxml"
                    )
            );
            VBox item = loader.load();
            NotificationItemController controller = loader.getController();
            controller.setNotification(notification);
            controller.initialize();
            return item;
        } catch (IOException e) {
            throw new RuntimeException("Failed to load notification item FXML", e);
        }
    }

    /**
     * Shows the notification popup stage positioned below this component.
     */
    private void showNotificationPopup() {
        Bounds bounds = localToScreen(getBoundsInLocal());
        popupStage.setX(bounds.getMaxX() - popupStage.getWidth());
        popupStage.setY(bounds.getMaxY() - popupStage.getHeight() - 25);
        popupStage.show();
        popupStage.requestFocus();
    }
}
