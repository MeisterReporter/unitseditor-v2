package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import org.rawedit.unitseditor.components.SvgImageView;

import java.util.function.Consumer;

/**
 * Makes the small icon buttons of the toolbars.
 */
public final class EditorButtons {

    private static final String ICONS = "/org/rawedit/unitseditor/assets/icons/";
    private static final String PADDING = "-fx-padding: 4;";

    private EditorButtons() {
    }

    public static SvgImageView icon(String name) {
        SvgImageView icon = new SvgImageView();
        icon.setFitWidth(16);
        icon.setFitHeight(16);
        icon.setPath(ICONS + name + ".svg");
        return icon;
    }

    public static Button button(String iconName, String tooltip, Runnable action) {
        Button button = new Button();
        button.getStyleClass().add("icon-button");
        button.setOnAction(event -> action.run());
        return prepare(button, iconName, tooltip);
    }

    public static ToggleButton toggle(String iconName, String tooltip, boolean selected, Consumer<Boolean> action) {
        ToggleButton button = new ToggleButton();
        button.setSelected(selected);
        prepare(button, iconName, tooltip);
        styleToggle(button);
        // Follows clicks as well as changes made by code
        button.selectedProperty().addListener((obs, old, value) -> {
            styleToggle(button);
            action.accept(value);
        });
        return button;
    }

    /**
     * Only a button that is on has a background, otherwise the others look as if they were on as well.
     */
    private static void styleToggle(ToggleButton button) {
        button.setStyle(button.isSelected() ? PADDING : PADDING + " -fx-background-color: transparent;"
                + " -fx-border-color: transparent;");
    }

    private static <T extends ButtonBase> T prepare(T button, String iconName, String tooltip) {
        button.setGraphic(icon(iconName));
        button.setTooltip(new Tooltip(tooltip));
        button.setAccessibleText(tooltip);
        // The viewport and the lists keep the keyboard
        button.setFocusTraversable(false);
        button.setStyle(PADDING);
        button.setMinSize(28, 28);
        return button;
    }
}
