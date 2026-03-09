package org.rawedit.unitseditor.components;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * Controller + self-loading component for a single notification toast card.
 *
 * <p>Handles its own slide-in and fade-out animations, as well as the auto-close timer.</p>
 */
public class NotificationCardController extends VBox {

    @FXML
    private Label cardTitle;
    @FXML
    private Label cardMessage;
    @FXML
    private HBox actionsBox;
    @FXML
    private Button closeButton;

    private Notification notification;

    /**
     * Called after the dismiss animation completes – used by NotificationCenter to remove from container.
     */
    private Consumer<NotificationCardController> onDismissed;

    public NotificationCardController() {
        loadFXML();
    }

    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource(
                        "org/rawedit/unitseditor/components/notification_card.fxml")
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
            setPadding(root.getPadding());
        } catch (IOException e) {
            throw new RuntimeException("Failed to load notification_card.fxml", e);
        }
    }

    @FXML
    private void initialize() {
        closeButton.setOnAction(e -> dismiss());
    }

    public void bind(Notification n, Consumer<NotificationCardController> onDismissed) {
        this.notification = n;
        this.onDismissed = onDismissed;

        cardTitle.textProperty().bind(n.titleProperty());
        cardMessage.textProperty().bind(n.messageProperty());

        // Build action links
        actionsBox.getChildren().clear();
        for (Notification.NotificationAction action : n.getActions()) {
            Hyperlink link = new Hyperlink(action.label());
            link.getStyleClass().add("notification-action");
            link.setOnAction(e -> {
                action.handler().run();
                dismiss();
            });
            actionsBox.getChildren().add(link);
        }
        actionsBox.setVisible(!n.getActions().isEmpty());
        actionsBox.setManaged(!n.getActions().isEmpty());

        // Slide in
        animateIn();

        // Auto-close timer
        if (n.getDurationMs() > 0) {
            PauseTransition pause = new PauseTransition(Duration.millis(n.getDurationMs()));
            pause.setOnFinished(e -> dismiss());
            pause.play();
        }
    }

    // ─────────────
    // Animations ──
    // ─────────────

    private void animateIn() {
        setOpacity(0);
        setTranslateX(40);

        FadeTransition fade = new FadeTransition(Duration.millis(200), this);
        fade.setFromValue(0);
        fade.setToValue(1);

        fade.play();
    }

    public void dismiss() {
        // Unbind before removing to avoid memory leaks
        cardTitle.textProperty().unbind();
        cardMessage.textProperty().unbind();

        FadeTransition fade = new FadeTransition(Duration.millis(180), this);
        fade.setFromValue(1);
        fade.setToValue(0);

        fade.play();

        fade.setOnFinished(e -> {
            NotificationManager.getInstance().dismiss(notification);
            if (onDismissed != null) onDismissed.accept(this);
        });
    }

    public Notification getNotification() {
        return notification;
    }
}