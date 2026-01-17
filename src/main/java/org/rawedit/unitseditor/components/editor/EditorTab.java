package org.rawedit.unitseditor.components.editor;

import javafx.event.Event;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Tab;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.unitseditor.components.LoadingComponent;
import org.rawedit.unitseditor.data.CustomButtonTypes;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.util.Optional;
import java.util.ResourceBundle;

public class EditorTab extends Tab {

    private static final ResourceBundle bundle = ResourceBundle.getBundle(
            "org/rawedit/unitseditor/bundle/dialogs",
            Language.getLocale(),
            CustomButtonTypes.class.getClassLoader()
    );

    private final File file;
    private final String name;
    private Editor editor;

    public EditorTab(File file, Editor editor) {
        this.file = file;
        setEditor(editor);

        name = file.getName();
        setText(name);
        setOnCloseRequest(this::requestEditorClose);
    }

    private void requestEditorClose(Event event) {
        if (editor.hasUnsavedChanges()) {
            boolean canClose = false;
            Alert alert = new DialogBuilder()
                    .setAlertType(Alert.AlertType.INFORMATION)
                    .setTitle(bundle.getString("editor_area.unsaved_changes.title"))
                    .setHeaderText(bundle.getString("editor_area.unsaved_changes.header"))
                    .setContentText(bundle.getString("editor_area.unsaved_changes.content"))
                    .build();
            alert.getButtonTypes().clear();
            alert.getButtonTypes().addAll(
                    CustomButtonTypes.SAVE,
                    CustomButtonTypes.DO_NOT_SAVE,
                    ButtonType.CANCEL
            );
            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent()) {
                if (result.get().equals(CustomButtonTypes.SAVE)) {
                    editor.save();
                    canClose = true;
                } else {
                    canClose = result.get().equals(CustomButtonTypes.DO_NOT_SAVE);
                }
            }
            if (!canClose)
                event.consume();
        }
    }

    public void updateUnsaved(boolean needsSaving) {
        setText(name + (needsSaving ? " *" : ""));
    }

    // ---------
    // Getter --
    // ---------

    public File getFile() {
        return file;
    }

    public Editor getEditor() {
        return editor;
    }

    public void setEditor(Editor editor) {
        this.editor = editor;
        if (editor != null) {
            setContent(this.editor.getNode());
            this.editor.addOnUnsavedChangesListener(this::updateUnsaved);
        } else {
            LoadingComponent loading = new LoadingComponent();
            loading.setText("Loading Editor for %s".formatted(this.file.getName()));
            setContent(loading);
        }
    }
}
