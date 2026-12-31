package org.rawedit.unitseditor.components;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.function.Function;

/**
 * The parts of a settings page: a column of rows, each with a label, a control and a hint below it.
 */
public final class Form {

    private Form() {
    }

    public static VBox page(Node... rows) {
        VBox page = new VBox(18, rows);
        page.getStyleClass().add("settings-page");
        return page;
    }

    public static VBox row(String text, Node control, Node... below) {
        Label label = new Label(text);
        label.getStyleClass().add("settings-label");
        VBox row = new VBox(6, label, control);
        row.getChildren().addAll(below);
        return row;
    }

    public static Label hint(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("settings-hint");
        return label;
    }

    public static void setShown(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    /** Shows the values of a choice by a name instead of their {@code toString()}. */
    public static <T> StringConverter<T> names(Function<T, String> name) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : name.apply(value);
            }

            @Override
            public T fromString(String string) {
                return null;
            }
        };
    }
}
