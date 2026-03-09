package org.rawedit.unitseditor.components;

import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.util.ResourceBundle;

/**
 * Overlay container that displays active toast notifications.
 *
 * <p>The container itself is mouse-transparent so it does not block the UI beneath it.
 * Individual {@link NotificationCardController} cards are not transparent and receive clicks.</p>
 *
 * <p>Embed anywhere in your scene – position is determined by the parent layout:</p>
 * <pre>{@code
 * StackPane root = ...;
 * StackPane.setAlignment(notificationCenter, Pos.BOTTOM_RIGHT);
 * root.getChildren().add(notificationCenter.getContainer());
 * }</pre>
 */
public class NotificationCenter extends Group {

    private VBox cardContainer;

    public NotificationCenter() {
        this.getStyleClass().add("notification-center-overlay");

        cardContainer = new VBox();
        cardContainer.setSpacing(8);
        cardContainer.setPickOnBounds(false);
        cardContainer.setPadding(new Insets(12));
        cardContainer.getStyleClass().add("notification-card-container");
        cardContainer.setMinWidth(350);
        cardContainer.setPrefWidth(Region.USE_COMPUTED_SIZE);
        cardContainer.setMaxWidth(Double.MAX_VALUE);
        cardContainer.setAlignment(Pos.BOTTOM_RIGHT);
        this.getChildren().add(cardContainer);

        StackPane.setAlignment(this, Pos.BOTTOM_RIGHT);

        // Container is click-through, individual cards are not
        setPickOnBounds(false);
        cardContainer.setPickOnBounds(false);
        observeManager();
    }

    private void observeManager() {
        NotificationManager.getInstance().getActive()
                .addListener((ListChangeListener<Notification>) change -> {
                    while (change.next()) {
                        if (change.wasAdded()) {
                            change.getAddedSubList().forEach(this::addCard);
                        }
                        // Removals are handled by the card's own dismiss animation
                    }
                });
    }

    private void addCard(Notification notification) {
        NotificationCardController card = new NotificationCardController();
        card.setMouseTransparent(false);
        card.bind(notification, dismissed -> cardContainer.getChildren().remove(dismissed));
        cardContainer.getChildren().add(card);
    }
}