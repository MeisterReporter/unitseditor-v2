package org.rawedit.unitseditor.components.editor;

import javafx.beans.binding.Bindings;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.settings.Language;

import java.util.ResourceBundle;

/**
 * Shown while no file is open: the shortcuts that help to get started.
 */
public class EmptyEditorHint extends VBox {

    public EmptyEditorHint() {
        ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), EmptyEditorHint.class.getClassLoader());
        getStyleClass().add("empty-editor-hint");
        setAlignment(Pos.CENTER);
        setMouseTransparent(true);

        GridPane shortcuts = new GridPane();
        shortcuts.setAlignment(Pos.CENTER);
        shortcuts.getStyleClass().add("shortcuts");
        String[][] rows = {{"game_files", "Shortcut+Shift+O"}, {"copilot", "Alt+3"},
                {"docs", "F1"}};
        for (String[] row : rows) {
            Label action = new Label(texts.getString("editor_area." + row[0]));
            GridPane.setHalignment(action, HPos.RIGHT);
            Label keys = new Label(KeyCombination.valueOf(row[1]).getDisplayText());
            keys.getStyleClass().add("key");
            shortcuts.addRow(shortcuts.getRowCount(), action, keys);
        }
        getChildren().addAll(new Label(texts.getString("editor_area.empty")), shortcuts);
    }

    public void setEditorArea(EditorArea area) {
        visibleProperty().bind(Bindings.isEmpty(area.getTabs()));
    }
}
