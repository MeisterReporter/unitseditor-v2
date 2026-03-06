package org.rawedit.unitseditor.components.editors;

import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;

import java.io.File;
import java.util.function.Consumer;

public class UnsupportedEditor extends StackPane implements Editor {

    private File file;

    private final EditorTab tab;
    private final Label label;

    public UnsupportedEditor(EditorTab tab) {
        this.tab = tab;
        VBox content = new VBox();
        content.setAlignment(Pos.CENTER);
        content.setSpacing(8);
        content.setFillWidth(true);
        label = new Label("");
        label.setWrapText(true);
        label.setStyle("-fx-font-size: 14px");
        Hyperlink openAnyway = new Hyperlink("Open Anyways");
        openAnyway.setOnAction(evt -> {
            setCursor(Cursor.WAIT);
            openAnyway.setCursor(Cursor.WAIT);
            tab.getTabPane().getTabs().remove(tab);
            Instance.forceOpenEditor(this.file, "txt");
            setCursor(Cursor.DEFAULT);
            tab.getOnClosed().handle(evt);
        });
        content.getChildren().addAll(label, openAnyway);
        this.getChildren().add(content);
    }

    @Override
    public void loadFile(File file) {
        // Do not load file
        this.file = file;
        this.label.setText("%s has an unsupported binary file format (%s).".formatted(
                file.getName(),
                FilenameUtils.getExtension(file.getAbsolutePath()).toUpperCase()
        ));
    }

    @Override
    public void save() {
        // Do not save file
    }

    @Override
    public void saveAs(File file) {
        // Do not save file
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return false;
    }

    @Override
    public File getCurrentFile() {
        return this.file;
    }

    @Override
    public void dispose() {
        this.file = null;
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        // There is no line to goto
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        // No changed can be made to that file
    }
}
