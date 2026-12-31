package org.rawedit.unitseditor.components.editors.form;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.util.ArrayList;
import java.util.List;

/**
 * Several text keys, each with its localized text.
 */
final class TextKeysControl extends FieldControl {

    private final VBox entries = new VBox(6);
    private final TextField input = new TextField();
    private final Label note = new Label();
    private final VBox box;
    private List<String> keys = List.of();
    private final List<TranslationInput> texts = new ArrayList<>();

    TextKeysControl(FormActions actions, Field field) {
        super(actions, field);
        input.setPromptText(text("list.add_text"));
        Suggestions suggestions = new Suggestions(input, () -> actions.options(this.field), this::add);
        input.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() != KeyCode.ENTER) return;
            add(input.getText());
            event.consume();
        });
        HBox add = new HBox(input, EditorUi.iconButton("keyboard_arrow_down", text("action.choose"),
                suggestions::toggle));
        HBox.setHgrow(input, Priority.ALWAYS);
        add.setAlignment(Pos.CENTER_LEFT);
        add.getStyleClass().add("form-input");
        note.getStyleClass().add("form-note");
        note.setWrapText(true);
        box = new VBox(6, entries, note, add);
        update();
    }

    private void add(String text) {
        input.clear();
        List<String> added = XmlEdits.items(text);
        if (added.isEmpty()) return;
        List<String> all = new ArrayList<>(keys);
        all.addAll(added);
        actions.setItems(field, all);
    }

    @Override
    protected void update() {
        List<String> current = XmlEdits.items(field.value());
        if (!current.equals(keys)) {
            keys = current;
            texts.clear();
            entries.getChildren().clear();
            for (int i = 0; i < keys.size(); i++) entries.getChildren().add(entry(i));
        }
        for (int i = 0; i < keys.size(); i++) texts.get(i).show(keys.get(i), true);
        note.setText(prompt());
        EditorUi.setShown(note, keys.isEmpty() && !note.getText().isEmpty());
        EditorUi.setShown(entries, !keys.isEmpty());
    }

    private Region entry(int index) {
        String key = keys.get(index);
        Label name = new Label(key);
        name.getStyleClass().add("form-key");
        HBox head = new HBox(name, EditorUi.spacer(),
                EditorUi.iconButton("editor/open_external", text("action.open"), () -> actions.open(field, key)),
                EditorUi.iconButton("close", text("action.remove"), () -> {
                    List<String> rest = new ArrayList<>(keys);
                    rest.remove(index);
                    actions.setItems(field, rest);
                }));
        head.setAlignment(Pos.CENTER_LEFT);
        TranslationInput text = new TranslationInput(actions);
        texts.add(text);
        VBox entry = new VBox(head, text);
        entry.getStyleClass().add("form-text-entry");
        return entry;
    }

    @Override
    Region node() {
        return box;
    }

    @Override
    void focus() {
        input.requestFocus();
    }
}
