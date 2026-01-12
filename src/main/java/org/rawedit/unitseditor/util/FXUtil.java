package org.rawedit.unitseditor.util;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Window;

import java.util.List;

public final class FXUtil {

    private FXUtil() {
    }

    public static Popup showPopup(Node owner, double screenX, double screenY, Node content) {
        content.setStyle("""
                -fx-background-color: -color-base-dark;
                -fx-padding: 8px;
                -fx-border-color: -color-border-dark;
                -fx-background-radius: 8px;
                -fx-border-radius: 8px;
                """ + content.getStyle());

        Popup popup = new Popup();
        popup.getContent().add(content);
        popup.setAutoHide(true);
        if (owner.getScene() != null && owner.getScene().getWindow() != null) {
            popup.show(owner.getScene().getWindow(), screenX, screenY);
        } else {
            popup.show((Window) null, screenX, screenY);
        }
        return popup;
    }

    public static Popup showSelectionPopup(Node owner, double screenX, double screenY,
                                           List<Node> items, double maxHeight, double itemHeight) {
        VBox container = new VBox();
        container.setSpacing(4);
        container.setAlignment(Pos.CENTER_LEFT);
        container.getChildren().addAll(items);
        container.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPrefWidth(Region.USE_COMPUTED_SIZE);
        if (maxHeight > 0) {
            scroll.setMaxHeight(maxHeight);
            scroll.setPrefViewportHeight(Math.min(maxHeight, items.size() * itemHeight + (Math.min(0, items.size() - 2) * 4) + 2));
        }

        return showPopup(owner, screenX, screenY, scroll);
    }

}
