package org.rawedit.unitseditor.components.editors.alamo;

import javafx.collections.FXCollections;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * Shows the properties of the selected element, a label and a control per row, grouped in titled sections.
 * <p>
 * An editor clears the pane and adds the rows again whenever something else is selected. Every control is created with
 * its value and reports only what the user changes.
 */
public class PropertyPane extends ScrollPane {

    private static final double LABEL_WIDTH = 112;

    private final VBox sections = new VBox(4);
    private GridPane grid;

    /**
     * Sections the user closed, by title. They stay closed when something else is selected.
     */
    private final Map<String, Boolean> expandedSections = new HashMap<>();
    private Object shownElement;

    public PropertyPane() {
        getStyleClass().add("no-contrast");
        sections.setPadding(new Insets(0, 4, 8, 4));
        setContent(sections);
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
    }

    /**
     * Shows the properties of an element. The pane stays where it was scrolled to if it is the same one as before.
     *
     * @param element what the properties belong to
     * @param rows    adds the sections and rows
     */
    public void show(Object element, Runnable rows) {
        double scroll = element != null && element == shownElement ? getVvalue() : 0;
        clear();
        shownElement = element;
        rows.run();
        // The new height has to be known to scroll
        applyCss();
        layout();
        setVvalue(scroll);
    }

    public void clear() {
        sections.getChildren().clear();
        grid = null;
        shownElement = null;
    }

    // -----------
    // Sections --
    // -----------

    /**
     * Starts a section. All rows go into it until the next one starts.
     */
    public void section(String title) {
        section(title, true);
    }

    /**
     * @param expanded whether the section is open until the user decides otherwise
     */
    public void section(String title, boolean expanded) {
        grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        ColumnConstraints labels = new ColumnConstraints(90, LABEL_WIDTH, LABEL_WIDTH);
        ColumnConstraints controls = new ColumnConstraints(120, 180, Double.MAX_VALUE);
        controls.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(labels, controls);

        TitledPane pane = new TitledPane(title, grid);
        pane.setAnimated(false);
        pane.setExpanded(expandedSections.getOrDefault(title, expanded));
        pane.expandedProperty().addListener((obs, old, value) -> expandedSections.put(title, value));
        sections.getChildren().add(pane);
    }

    // -------
    // Rows --
    // -------

    /**
     * Adds a row with any control.
     */
    public void row(String label, Node control) {
        Label text = new Label(label);
        text.setTooltip(new Tooltip(label));
        text.setLabelFor(control);
        text.setWrapText(true);
        text.setMinHeight(USE_PREF_SIZE);
        GridPane.setValignment(text, control instanceof VBox ? VPos.TOP : VPos.CENTER);
        int row = grid.getRowCount();
        grid.add(text, 0, row);
        grid.add(control, 1, row);
    }

    /**
     * Adds a control that takes the whole width.
     */
    public void wide(Node control) {
        GridPane.setHalignment(control, HPos.LEFT);
        grid.add(control, 0, grid.getRowCount(), 2, 1);
    }

    /**
     * Adds a value that can only be read.
     */
    public Label info(String label, String value) {
        Label text = new Label(value);
        text.setTooltip(new Tooltip(value));
        row(label, text);
        return text;
    }

    /**
     * Adds a small explanation.
     */
    public void hint(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("caption");
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        wide(label);
    }

    public CommitField text(String label, String value, Consumer<String> onChange) {
        CommitField field = new CommitField(value, onChange);
        row(label, field);
        return field;
    }

    /**
     * Adds a number with decimals.
     */
    public NumberField number(String label, double value, double min, double max, double step,
                              DoubleConsumer onChange) {
        NumberField field = new NumberField(value, false, min, max, step, onChange);
        row(label, field);
        return field;
    }

    public NumberField number(String label, double value, double step, DoubleConsumer onChange) {
        return number(label, value, -Float.MAX_VALUE, Float.MAX_VALUE, step, onChange);
    }

    /**
     * Adds a share that is stored from 0 to 1 and shown in percent.
     */
    public NumberField percent(String label, double value, double min, double max, DoubleConsumer onChange) {
        // More digits than this are only noise of the conversion
        double shown = Math.round(value * 1E6) / 1E4;
        return number(label, shown, min * 100, max * 100, 5, percent -> onChange.accept(percent / 100));
    }

    public NumberField integer(String label, int value, int min, int max, IntConsumer onChange) {
        NumberField field = new NumberField(value, true, min, max, 1, number -> onChange.accept((int) number));
        row(label, field);
        return field;
    }

    public CheckBox check(String label, boolean value, Consumer<Boolean> onChange) {
        CheckBox box = new CheckBox(label);
        box.setWrapText(true);
        box.setMinHeight(USE_PREF_SIZE);
        box.setSelected(value);
        box.setOnAction(event -> onChange.accept(box.isSelected()));
        wide(box);
        return box;
    }

    /**
     * Adds a choice from a list.
     *
     * @param selected index of the current value, or -1 if it is none of them
     */
    public ComboBox<String> choice(String label, List<String> values, int selected, IntConsumer onChange) {
        ComboBox<String> box = new ComboBox<>(FXCollections.observableArrayList(values));
        box.getSelectionModel().select(selected);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setOnAction(event -> {
            int index = box.getSelectionModel().getSelectedIndex();
            if (index >= 0) onChange.accept(index);
        });
        row(label, box);
        return box;
    }

    /**
     * Adds several numbers that belong together, like a position.
     *
     * @param tools buttons behind the numbers
     */
    public NumberField[] vector(String label, float[] value, double step, Consumer<float[]> onChange, Node... tools) {
        float[] current = value.clone();
        NumberField[] fields = new NumberField[value.length];
        HBox box = new HBox(4);
        for (int i = 0; i < value.length; i++) {
            int component = i;
            fields[i] = new NumberField(value[i], false, -Float.MAX_VALUE, Float.MAX_VALUE, step, number -> {
                // The other fields may show newer values by now
                for (int j = 0; j < current.length; j++) {
                    current[j] = Float.parseFloat(fields[j].isEdited() ? NumberField.format(current[j], false)
                            : fields[j].getText());
                }
                current[component] = (float) number;
                onChange.accept(current.clone());
            });
            // Three numbers need every pixel
            fields[i].setStyle("-fx-padding: 4 4 4 4;");
            HBox.setHgrow(fields[i], Priority.ALWAYS);
            box.getChildren().add(fields[i]);
        }
        box.getChildren().addAll(tools);
        row(label, box);
        return fields;
    }

    /**
     * Adds a color. The components are shown as numbers as well, because they may be greater than 1.
     *
     * @param value red, green, blue and possibly more, which the color picker does not touch
     * @param tools buttons behind the color picker
     */
    public void color(String label, float[] value, Consumer<float[]> onChange, Node... tools) {
        ColorPicker picker = new ColorPicker(colorOf(value));
        picker.setMaxWidth(Double.MAX_VALUE);
        NumberField[] fields = vector(label, value, 0.05, changed -> {
            picker.setValue(colorOf(changed));
            onChange.accept(changed);
        });
        picker.setOnAction(event -> {
            Color color = picker.getValue();
            float[] changed = new float[value.length];
            for (int i = 0; i < changed.length; i++) changed[i] = Float.parseFloat(fields[i].getText());
            changed[0] = (float) color.getRed();
            changed[1] = (float) color.getGreen();
            changed[2] = (float) color.getBlue();
            for (int i = 0; i < 3; i++) fields[i].showValue(changed[i]);
            onChange.accept(changed);
        });
        HBox.setHgrow(picker, Priority.ALWAYS);
        HBox box = new HBox(4, picker);
        box.getChildren().addAll(tools);
        row("", box);
    }

    private static Color colorOf(float[] value) {
        return Color.color(Math.clamp(value[0], 0, 1), Math.clamp(value[1], 0, 1), Math.clamp(value[2], 0, 1));
    }
}
