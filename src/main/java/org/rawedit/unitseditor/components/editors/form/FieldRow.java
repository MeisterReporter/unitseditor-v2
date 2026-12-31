package org.rawedit.unitseditor.components.editors.form;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.docs.TagValidator;

import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * A tag in the form: its name, the control for its value, a button to remove it and below what is wrong with it. A block
 * has the rows of its own tags instead of a control.
 */
final class FieldRow extends VBox {

    private final FormActions actions;
    private final Label name = new Label();
    private final VBox problems = new VBox();
    private final Button remove;
    private final FieldControl control;
    /** The rows of a block, or null. */
    private final VBox children;
    private final Label title = new Label();
    private final Button add;
    private Field field;

    /**
     * @param onAdd called with the button to add something to a block
     */
    FieldRow(FormActions actions, Field field, ResourceBundle problemTexts, Consumer<Button> onAdd) {
        this.actions = actions;
        this.field = field;
        getStyleClass().add("form-row");
        name.getStyleClass().add("form-name");
        name.setWrapText(true);
        name.setMinHeight(USE_PREF_SIZE);
        problems.getStyleClass().add("form-problems");
        remove = EditorUi.iconButton("close", text("action.remove_tag"), () -> actions.remove(this.field));
        remove.setGraphic(EditorUi.icon("close", 14));
        remove.getStyleClass().add("form-remove");
        add = EditorUi.iconButton("add", text(isAbilities(field) ? "action.add_ability" : "action.add_tag"), () -> {
        });
        add.setOnAction(event -> onAdd.accept(add));
        HBox line = new HBox(8);
        if (field.kind() == FieldKind.BLOCK) {
            control = null;
            children = new VBox();
            children.getStyleClass().add("form-block");
            title.getStyleClass().add("form-key");
            name.getStyleClass().add("form-block-name");
            line.setAlignment(Pos.CENTER_LEFT);
            line.getChildren().addAll(name, title, EditorUi.spacer(), add, remove);
            getChildren().addAll(line, children, problems);
        } else {
            children = null;
            control = FieldControl.of(actions, field);
            Region node = control.node();
            HBox.setHgrow(node, Priority.ALWAYS);
            // Next to the first line if the control has several
            line.setAlignment(Pos.TOP_LEFT);
            line.getChildren().addAll(name, node, remove);
            getChildren().addAll(line, problems);
        }
        show(field, problemTexts);
    }

    private static boolean isAbilities(Field field) {
        return field.tag().equalsIgnoreCase("Unit_Abilities_Data");
    }

    private String text(String key) {
        return actions.texts().getString(key);
    }

    void show(Field field, ResourceBundle problemTexts) {
        this.field = field;
        name.setText(field.tag());
        name.getStyleClass().removeAll("unset", "repeated");
        if (!field.set()) name.getStyleClass().add("unset");
        else if (field.isRepeated() && children == null) name.getStyleClass().add("repeated");
        Tooltip tooltip = new Tooltip(field.doc() == null ? field.tag()
                : field.tag() + "\n" + field.doc().text().replaceAll("[*`]", ""));
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(460);
        name.setTooltip(tooltip);
        // A tag the user has just added can be taken away again
        remove.setVisible(true);
        remove.setDisable(!field.set());
        if (control != null) {
            control.show(field);
        } else {
            title.setText(field.value());
            EditorUi.setShown(children, !field.children().isEmpty());
        }
        name.getStyleClass().removeAll("error", "warning");
        field.findings().stream().map(TagValidator.Finding::severity).min(java.util.Comparator.naturalOrder())
                .filter(s -> s != TagValidator.Severity.INFO).ifPresent(s -> name.getStyleClass()
                        .add(s == TagValidator.Severity.ERROR ? "error" : "warning"));
        List<Node> lines = field.findings().stream().<Node>map(f -> problem(f, problemTexts)).toList();
        problems.getChildren().setAll(lines);
        EditorUi.setShown(problems, !lines.isEmpty());
    }

    private static Label problem(TagValidator.Finding finding, ResourceBundle texts) {
        Label label = new Label(finding.message(texts));
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.getStyleClass().add("form-problem");
        switch (finding.severity()) {
            case ERROR -> label.getStyleClass().add("error");
            case WARNING -> label.getStyleClass().add("warning");
            case INFO -> {
            }
        }
        return label;
    }

    Field field() {
        return field;
    }

    VBox children() {
        return children;
    }

    void focusControl() {
        if (control != null) control.focus();
    }
}
