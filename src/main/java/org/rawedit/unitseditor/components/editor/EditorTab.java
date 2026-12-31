package org.rawedit.unitseditor.components.editor;

import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.ResourceLocation;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.fxmisc.richtext.CodeArea;
import javafx.scene.layout.Priority;
import javafx.scene.layout.HBox;
import javafx.scene.layout.BorderPane;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.Node;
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
import java.io.IOException;
import java.util.ResourceBundle;

public class EditorTab extends Tab {

    private static final ResourceBundle bundle = ResourceBundle.getBundle(
            "org/rawedit/unitseditor/bundle/dialogs",
            Language.getLocale(),
            CustomButtonTypes.class.getClassLoader()
    );

    private static final ResourceBundle texts = ResourceBundle.getBundle(
            "org/rawedit/unitseditor/bundle/components", Language.getLocale(), EditorTab.class.getClassLoader());

    private File file;
    private String name;
    private Editor editor;
    /** The state of the file the editor last read or wrote. */
    private Stamp stamp;
    /** Shown above the editor if another program changed the file while it has unsaved changes. */
    private Node conflict;

    private record Stamp(long modified, long size) {

        static Stamp of(File file) {
            return new Stamp(file.lastModified(), file.length());
        }
    }

    public EditorTab(File file, Editor editor) {
        this.file = file;
        name = file.getName();
        setEditor(editor);

        setText(name);
        setOnCloseRequest(this::requestEditorClose);
    }

    private void requestEditorClose(Event event) {
        if (!confirmClose()) event.consume();
    }

    /**
     * Asks what to do with unsaved changes, if there are any.
     *
     * @return whether the editor can be closed
     */
    public boolean confirmClose() {
        if (editor == null || !editor.hasUnsavedChanges()) return true;
        if (getTabPane() != null) getTabPane().getSelectionModel().select(this);
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.WARNING)
                .setTitle(bundle.getString("editor_area.unsaved_changes.title"))
                .setHeaderText(bundle.getString("editor_area.unsaved_changes.header").formatted(name))
                .setContentText(bundle.getString("editor_area.unsaved_changes.content"))
                .build();
        alert.getButtonTypes().setAll(CustomButtonTypes.SAVE, CustomButtonTypes.DO_NOT_SAVE, ButtonType.CANCEL);
        ButtonType answer = alert.showAndWait().orElse(ButtonType.CANCEL);
        if (answer.equals(CustomButtonTypes.SAVE)) {
            editor.save();
            // Saving can fail, and then the changes would be lost
            return !editor.hasUnsavedChanges();
        }
        return answer.equals(CustomButtonTypes.DO_NOT_SAVE);
    }

    public void updateUnsaved(boolean needsSaving) {
        // Saving, or undoing everything, ends in the state of the file
        if (!needsSaving && conflict == null) stamp = Stamp.of(file);
        setText(name + (needsSaving ? " ●" : ""));
    }

    // ----------------------------
    // Changes by other programs --
    // ----------------------------

    /**
     * Whether the file has another content than the editor has read or written.
     */
    boolean isOutdated() {
        if (!file.isFile() || Stamp.of(file).equals(stamp)) return false;
        CodeArea area = editor.codeArea();
        if (area == null) return true;
        try {
            if (!TextFile.read(file).text().replace("\r\n", "\n").equals(area.getText())) return true;
            stamp = Stamp.of(file);
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    /** Lets the user decide between the file and the unsaved changes. */
    void showConflict() {
        if (conflict != null) return;
        conflict = banner(texts.getString("file_changed.banner"),
                button("file_changed.reload", () -> {
                    if (getTabPane() instanceof EditorArea area) area.reload(this);
                }),
                button("file_changed.keep", () -> {
                    conflict = null;
                    stamp = Stamp.of(file);
                    showEditor();
                }));
        showEditor();
    }

    private static Button button(String key, Runnable action) {
        Button button = new Button(texts.getString(key));
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setOnAction(e -> action.run());
        return button;
    }

    private static HBox banner(String text, Button... buttons) {
        Label label = new Label(text);
        label.setMinWidth(0);
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox banner = new HBox(12, label, space);
        banner.getChildren().addAll(buttons);
        banner.getStyleClass().add("game-file-banner");
        return banner;
    }

    // ---------
    // Getter --
    // ---------

    public File getFile() {
        return file;
    }

    /** The editor saved its content as another file. */
    void setFile(File file) {
        this.file = file;
        name = file.getName();
        conflict = null;
        updateUnsaved(editor.hasUnsavedChanges());
        showEditor();
    }

    private void showEditor() {
        ResourceLocation location = GameFiles.locationOf(file);
        Node node = editor.getNode();
        if (getContent() instanceof BorderPane old && old.getCenter() == node) old.setCenter(null);
        VBox banners = new VBox();
        if (location != null) {
            banners.getChildren().add(banner(texts.getString("game_file.banner").formatted(location.describe()),
                    button("game_file.copy", () -> {
                        if (getTabPane() instanceof EditorArea area) area.copyToMod(this);
                    })));
        }
        if (conflict != null) banners.getChildren().add(conflict);
        if (banners.getChildren().isEmpty()) {
            setContent(node);
            return;
        }
        // The old content must be gone first, a node has only one parent
        setContent(null);
        BorderPane pane = new BorderPane(node);
        pane.setTop(banners);
        setContent(pane);
    }

    public Editor getEditor() {
        return editor;
    }

    public void setEditor(Editor editor) {
        this.editor = editor;
        if (editor != null) {
            stamp = Stamp.of(file);
            showEditor();
            this.editor.addOnUnsavedChangesListener(this::updateUnsaved);
        } else {
            LoadingComponent loading = new LoadingComponent();
            loading.setText(texts.getString("editor.loading").formatted(this.file.getName()));
            setContent(loading);
        }
    }
}
