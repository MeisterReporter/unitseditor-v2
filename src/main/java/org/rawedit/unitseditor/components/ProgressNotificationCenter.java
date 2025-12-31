package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;

import java.io.IOException;
import java.util.List;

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
        loader.setController(this);

        try {
            HBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            setSpacing(8);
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
            installResizeHandler(stage, popupRoot);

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

    /**
     * Installs resize and drag handlers for the popup stage.
     */
    private void installResizeHandler(Stage stage, VBox container) {
        final double[] lastX = {0};
        final double[] lastY = {0};
        final int RESIZE_MARGIN = 10;
        final double MIN_WIDTH = 300;
        final double MIN_HEIGHT = 150;
        final double MAX_WIDTH = 800;
        final double MAX_HEIGHT = 600;

        // State tracking
        final boolean[] isDragging = {false};
        final boolean[] isResizing = {false};
        final String[] resizeDirection = {""};

        container.setOnMouseMoved(event -> {
            if (isDragging[0] || isResizing[0]) {
                return;
            }

            double x = event.getX();
            double y = event.getY();
            double containerWidth = container.getWidth();
            double containerHeight = container.getHeight();

            double headerHeight = 50;

            boolean nearLeft = x < RESIZE_MARGIN;
            boolean nearRight = x > containerWidth - RESIZE_MARGIN;
            boolean nearTop = y < RESIZE_MARGIN;
            boolean nearBottom = y > containerHeight - RESIZE_MARGIN;
            boolean inHeader = y < headerHeight;

            if ((nearLeft || nearRight) && (nearTop || nearBottom)) {
                if ((nearLeft && nearTop) || (nearRight && nearBottom)) {
                    container.setCursor(javafx.scene.Cursor.NW_RESIZE);
                } else {
                    container.setCursor(javafx.scene.Cursor.NE_RESIZE);
                }
            } else if (nearLeft || nearRight) {
                container.setCursor(javafx.scene.Cursor.H_RESIZE);
            } else if (nearTop || nearBottom) {
                container.setCursor(javafx.scene.Cursor.V_RESIZE);
            } else if (inHeader) {
                container.setCursor(javafx.scene.Cursor.OPEN_HAND);
            } else {
                container.setCursor(javafx.scene.Cursor.DEFAULT);
            }
        });

        container.setOnMousePressed(event -> {
            lastX[0] = event.getScreenX();
            lastY[0] = event.getScreenY();

            double x = event.getX();
            double y = event.getY();
            double containerWidth = container.getWidth();
            double containerHeight = container.getHeight();

            boolean nearLeft = x < RESIZE_MARGIN;
            boolean nearRight = x > containerWidth - RESIZE_MARGIN;
            boolean nearTop = y < RESIZE_MARGIN;
            boolean nearBottom = y > containerHeight - RESIZE_MARGIN;
            boolean inHeader = y < 50;

            if (nearLeft || nearRight || nearTop || nearBottom) {
                isResizing[0] = true;

                resizeDirection[0] = "";
                if (nearTop) resizeDirection[0] += "TOP";
                if (nearBottom) resizeDirection[0] += "BOTTOM";
                if (nearLeft) resizeDirection[0] += "LEFT";
                if (nearRight) resizeDirection[0] += "RIGHT";
            } else if (inHeader) {
                isDragging[0] = true;
                container.setCursor(javafx.scene.Cursor.CLOSED_HAND);
            }
        });

        container.setOnMouseDragged(event -> {
            double x = event.getScreenX();
            double y = event.getScreenY();
            double deltaX = x - lastX[0];
            double deltaY = y - lastY[0];

            if (isResizing[0]) {
                double newWidth = stage.getWidth();
                double newHeight = stage.getHeight();
                double newX = stage.getX();
                double newY = stage.getY();

                String direction = resizeDirection[0];

                if (direction.contains("LEFT")) {
                    newWidth = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, stage.getWidth() - deltaX));
                    newX = stage.getX() + (stage.getWidth() - newWidth);
                } else if (direction.contains("RIGHT")) {
                    newWidth = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, stage.getWidth() + deltaX));
                }

                if (direction.contains("TOP")) {
                    newHeight = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, stage.getHeight() - deltaY));
                    newY = stage.getY() + (stage.getHeight() - newHeight);
                } else if (direction.contains("BOTTOM")) {
                    newHeight = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, stage.getHeight() + deltaY));
                }

                stage.setWidth(newWidth);
                stage.setHeight(newHeight);
                stage.setX(newX);
                stage.setY(newY);
            } else if (isDragging[0]) {
                stage.setX(stage.getX() + deltaX);
                stage.setY(stage.getY() + deltaY);
            }

            lastX[0] = x;
            lastY[0] = y;
        });

        container.setOnMouseReleased(event -> {
            isDragging[0] = false;
            isResizing[0] = false;
            resizeDirection[0] = "";

            double y = event.getY();

            if (y < 50) {
                container.setCursor(javafx.scene.Cursor.OPEN_HAND);
            } else {
                container.setCursor(javafx.scene.Cursor.DEFAULT);
            }
        });
    }
}
