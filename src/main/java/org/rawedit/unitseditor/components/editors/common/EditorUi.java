package org.rawedit.unitseditor.components.editors.common;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the parts all asset editors share: icon buttons, titled sections and rows of the side panel.
 */
public final class EditorUi {

    private static final String ICONS = "/org/rawedit/unitseditor/assets/icons/";
    private static final Pattern VIEW_BOX = Pattern.compile("viewBox=\"([^\"]+)\"");
    private static final Pattern PATH = Pattern.compile("<path[^>]*? d=\"([^\"]+)\"");
    private static final Map<String, Icon> CACHE = new ConcurrentHashMap<>();

    /** The outline of an icon and its coordinate system. */
    private record Icon(String path, double x, double y, double size) {
    }

    private EditorUi() {
    }

    /**
     * An icon as vector shape, which is faster to create than a rendered image and takes its colour from the style
     * sheet ({@code .editor-icon}).
     *
     * @param name file name below {@code assets/icons} without extension, e.g. {@code save} or {@code editor/undo}
     */
    public static Node icon(String name, double size) {
        Icon icon = CACHE.computeIfAbsent(name, EditorUi::loadIcon);
        SVGPath shape = new SVGPath();
        shape.setContent(icon.path);
        shape.getStyleClass().add("editor-icon");
        shape.getTransforms().addAll(new Scale(size / icon.size, size / icon.size), new Translate(-icon.x, -icon.y));
        shape.setManaged(false);
        Region box = new StackPane(shape);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        return box;
    }

    private static Icon loadIcon(String name) {
        try (InputStream in = EditorUi.class.getResourceAsStream(ICONS + name + ".svg")) {
            if (in != null) {
                String svg = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                Matcher box = VIEW_BOX.matcher(svg);
                StringBuilder path = new StringBuilder();
                Matcher paths = PATH.matcher(svg);
                while (paths.find()) {
                    path.append(paths.group(1)).append(' ');
                }
                if (box.find()) {
                    String[] values = box.group(1).trim().split("[ ,]+");
                    return new Icon(path.toString(), Double.parseDouble(values[0]), Double.parseDouble(values[1]),
                            Double.parseDouble(values[2]));
                }
            }
        } catch (IOException e) {
            Logger.getClientInstance().error(e);
        }
        Logger.getClientInstance().warning("Icon not found: " + name);
        return new Icon("", 0, 0, 24);
    }

    private static <T extends ButtonBase> T toolButton(T button, String icon, String tooltip) {
        if (icon != null) {
            button.setGraphic(icon(icon, 18));
        }
        button.setTooltip(new Tooltip(tooltip));
        button.getStyleClass().add("tool-button");
        button.setFocusTraversable(false);
        button.setMnemonicParsing(false);
        button.setMinWidth(Region.USE_PREF_SIZE);
        return button;
    }

    /**
     * A flat button for the toolbar.
     */
    public static Button iconButton(String icon, String tooltip, Runnable action) {
        Button button = toolButton(new Button(), icon, tooltip);
        button.setOnAction(event -> action.run());
        return button;
    }

    /**
     * A flat button for the toolbar with a short text instead of an icon.
     */
    public static Button textButton(String text, String tooltip, Runnable action) {
        Button button = toolButton(new Button(text), null, tooltip);
        button.getStyleClass().add("tool-text");
        button.setOnAction(event -> action.run());
        return button;
    }

    public static ToggleButton iconToggle(String icon, String tooltip) {
        return toolButton(new ToggleButton(), icon, tooltip);
    }

    public static ToggleButton textToggle(String text, String tooltip) {
        return toolButton(new ToggleButton(text), null, tooltip);
    }

    /**
     * A normal button with icon and text for the side panel, as wide as the panel.
     */
    public static Button actionButton(String icon, String text, Runnable action) {
        Button button = new Button(text);
        if (icon != null) {
            button.setGraphic(icon(icon, 16));
            button.setGraphicTextGap(6);
        }
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMnemonicParsing(false);
        button.setOnAction(event -> action.run());
        return button;
    }

    /**
     * A thin vertical line between groups of the toolbar.
     */
    public static Node separator() {
        Region line = new Region();
        line.getStyleClass().add("toolbar-separator");
        HBox.setMargin(line, new Insets(0, 6, 0, 6));
        return line;
    }

    /**
     * Takes all remaining space of a row.
     */
    public static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /**
     * A titled group of the side panel.
     */
    public static VBox section(String title, Node... children) {
        VBox section = new VBox();
        section.getStyleClass().add("side-section");
        Label label = new Label(title);
        label.getStyleClass().add("section-title");
        section.getChildren().add(label);
        section.getChildren().addAll(children);
        return section;
    }

    /**
     * Shows or hides a part and its space.
     */
    public static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /**
     * Children of equal width next to each other.
     */
    public static HBox row(Region... children) {
        HBox row = new HBox(6, children);
        for (Region child : children) {
            child.setMaxWidth(Double.MAX_VALUE);
            child.setPrefWidth(10);
            HBox.setHgrow(child, Priority.ALWAYS);
        }
        return row;
    }

    /**
     * A grid with names on the left and values or controls on the right.
     */
    public static GridPane fields() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(6);
        ColumnConstraints names = new ColumnConstraints();
        names.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        grid.getColumnConstraints().addAll(names, values);
        return grid;
    }

    public static Label addField(GridPane grid, String name, Region control) {
        Label label = new Label(name);
        label.getStyleClass().add("field-name");
        control.setMaxWidth(Double.MAX_VALUE);
        grid.addRow(grid.getRowCount(), label, control);
        return label;
    }

    /**
     * Adds a row with a text value and returns the label of the value.
     */
    public static Label addValue(GridPane grid, String name) {
        Label value = new Label();
        value.getStyleClass().add("field-value");
        value.setWrapText(true);
        addField(grid, name, value);
        return value;
    }

    /**
     * A small explanation below a control.
     */
    public static Label hint(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("hint");
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    /**
     * A file size with a unit, e.g. "1.4 MB".
     */
    public static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return "%.1f KB".formatted(bytes / 1024.0);
        }
        return "%.1f MB".formatted(bytes / (1024.0 * 1024));
    }

    /**
     * A time in seconds as m:ss.mmm.
     */
    public static String formatTime(double seconds) {
        long milliseconds = Math.round(Math.max(seconds, 0) * 1000);
        return "%d:%02d.%03d".formatted(milliseconds / 60000, milliseconds / 1000 % 60, milliseconds % 1000);
    }
}
