package org.rawedit.unitseditor.components.editors.form;

import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.util.ArrayList;
import java.util.List;

/**
 * Several names as chips that can be removed, and a field to add more. A double click on a chip opens what it names.
 */
final class ListControl extends FieldControl {

    /** Longer lists are cut off until the user wants to see all. */
    private static final int SHOWN = 12, INHERITED = 2;

    private final FlowPane pane = new FlowPane(4, 4);
    private final TextField input = new TextField();
    private final Suggestions suggestions;
    private final HBox add;
    private List<String> items = List.of();
    private String prompt = "";
    private boolean showAll;

    ListControl(FormActions actions, Field field) {
        super(actions, field);
        pane.getStyleClass().add("form-chips");
        // Otherwise the pane asks for its whole content in one line
        pane.setPrefWrapLength(200);
        pane.setMinWidth(0);
        input.setPromptText(text("list.add"));
        input.setPrefColumnCount(8);
        suggestions = new Suggestions(input, () -> actions.options(this.field), this::add);
        input.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                add(input.getText());
                event.consume();
            } else if (event.getCode() == KeyCode.BACK_SPACE && input.getText().isEmpty() && !items.isEmpty()) {
                write(items.subList(0, items.size() - 1));
            }
        });
        input.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) add(input.getText());
        });
        add = new HBox(input, EditorUi.iconButton("keyboard_arrow_down", text("action.choose"), suggestions::toggle));
        add.getStyleClass().addAll("form-input", "chip-input");
        rebuild();
    }

    private void add(String text) {
        input.clear();
        // The list of a variant replaces the inherited one, so adding to it has to start with that
        List<String> before = items.isEmpty() && !field.set() && !field.mixed() && field.inherited() != null
                ? XmlEdits.items(field.inherited().value()) : items;
        List<String> added = XmlEdits.items(text).stream()
                .filter(name -> before.stream().noneMatch(name::equalsIgnoreCase)).toList();
        if (added.isEmpty()) return;
        List<String> all = new ArrayList<>(before);
        all.addAll(added);
        write(all);
    }

    private void write(List<String> changed) {
        items = List.copyOf(changed);
        rebuild();
        actions.setItems(field, items);
    }

    @Override
    protected void update() {
        List<String> current = XmlEdits.items(field.value());
        if (current.equals(items) && prompt().equals(prompt)) return;
        items = current;
        rebuild();
    }

    private void rebuild() {
        boolean first = pane.getChildren().isEmpty();
        if (first) items = XmlEdits.items(field.value());
        prompt = prompt();
        List<Region> chips = new ArrayList<>();
        int shown = showAll || items.size() <= SHOWN + 2 ? items.size() : SHOWN;
        for (int i = 0; i < shown; i++) chips.add(chip(i));
        if (shown < items.size()) {
            Hyperlink more = new Hyperlink(text("list.more", items.size() - shown));
            more.setOnAction(event -> {
                showAll = true;
                rebuild();
            });
            chips.add(more);
        }
        if (items.isEmpty() && !prompt.isEmpty()) {
            Label note = new Label(prompt);
            note.getStyleClass().add("form-note");
            note.setMinWidth(0);
            note.maxWidthProperty().bind(pane.widthProperty());
            if (field.inherited() != null) note.setTooltip(new Tooltip(String.join("\n",
                    XmlEdits.items(field.inherited().value()))));
            chips.add(note);
        }
        // The input stays where it is, so that it keeps the focus
        if (first) pane.getChildren().add(add);
        pane.getChildren().remove(0, pane.getChildren().size() - 1);
        pane.getChildren().addAll(0, chips);
    }

    /** Of a long inherited list only the beginning. */
    @Override
    protected String prompt() {
        if (field.mixed() || field.set() || field.inherited() == null) return super.prompt();
        List<String> inherited = XmlEdits.items(field.inherited().value());
        if (inherited.size() <= INHERITED) return super.prompt();
        return text("value.inherited", String.join(", ", inherited.subList(0, INHERITED)) + ", … ("
                + inherited.size() + ")", field.inherited().origin());
    }

    private Region chip(int index) {
        String name = items.get(index);
        Label label = new Label(name);
        label.setMinWidth(0);
        Button remove = EditorUi.iconButton("close", text("action.remove"), () -> {
            List<String> rest = new ArrayList<>(items);
            rest.remove(index);
            write(rest);
        });
        remove.setGraphic(EditorUi.icon("close", 12));
        remove.setMinWidth(Region.USE_PREF_SIZE);
        HBox chip = new HBox(label, remove);
        chip.getStyleClass().add("form-chip");
        chip.maxWidthProperty().bind(pane.widthProperty());
        chip.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) actions.open(field, name);
        });
        return chip;
    }

    @Override
    Region node() {
        return pane;
    }

    @Override
    void focus() {
        input.requestFocus();
    }
}
