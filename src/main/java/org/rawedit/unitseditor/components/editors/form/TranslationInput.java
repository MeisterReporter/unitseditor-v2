package org.rawedit.unitseditor.components.editors.form;

import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.StackPane;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.util.StringUtil;

/**
 * The localized text of a key, on several lines if it is long.
 */
final class TranslationInput extends StackPane {

    private static final int ONE_LINE = 60;

    private final FormActions actions;
    private String key = "";
    private TextInputControl input;
    private boolean updating;

    TranslationInput(FormActions actions) {
        this.actions = actions;
        getStyleClass().add("form-translation");
    }

    /**
     * @param editable whether the key belongs to the object itself
     */
    void show(String key, boolean editable) {
        this.key = key;
        EditorUi.setShown(this, !key.isBlank() && Translations.language() != null);
        if (!isVisible()) return;
        String text = Translations.get(key);
        String value = text == null ? "" : text.replace("\r", "");
        boolean lines = value.length() > ONE_LINE || value.contains("\n");
        // Not in the middle of a word
        if (input == null || !input.isFocused() && lines != input instanceof TextArea) create(lines);
        updating = true;
        if (!input.getText().equals(value)) {
            int caret = input.getCaretPosition();
            input.setText(value);
            input.positionCaret(Math.min(caret, input.getLength()));
        }
        updating = false;
        input.setEditable(editable);
        input.setPromptText(actions.texts().getString("text.missing").formatted(StringUtil.toTitleCase(Translations.language(), " ")));
    }

    private void create(boolean lines) {
        if (lines) {
            TextArea area = new TextArea();
            area.setWrapText(true);
            area.setPrefRowCount(3);
            input = area;
        } else {
            input = new TextField();
        }
        input.textProperty().addListener((obs, old, text) -> {
            if (!updating) actions.translations().set(key, text);
        });
        getChildren().setAll(input);
    }
}
