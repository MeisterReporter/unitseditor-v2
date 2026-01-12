package org.rawedit.unitseditor.components.editors;

import javafx.scene.Node;
import org.rawedit.unitseditor.editor.Editor;

import java.io.File;
import java.util.function.Consumer;

public class AlamoObjectViewer implements Editor {

    @Override
    public void loadFile(File file) {

    }

    @Override
    public void save() {

    }

    @Override
    public void saveAs(File file) {

    }

    @Override
    public Node getNode() {
        return null;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return false;
    }

    @Override
    public File getCurrentFile() {
        return null;
    }

    @Override
    public void dispose() {

    }

    @Override
    public void gotoLineColumn(int line, int column) {

    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {

    }
}
