package org.rawedit.unitseditor.editor;

import javafx.scene.Node;

import java.io.File;
import java.util.function.Consumer;

/**
 * Interface for all editor types
 */
public interface Editor {

    /**
     * Loads a file into the editor
     */
    void loadFile(File file);

    /**
     * Saves the current file
     */
    void save();

    /**
     * Saves under a new name
     */
    void saveAs(File file);

    /**
     * Returns the UI node
     */
    Node getNode();

    default SidebarItem[] sidebarItems() {
        return new SidebarItem[0];
    }

    default Node[] bottomBarItems() {
        return new Node[0];
    }

    /**
     * Checks if there are unsaved changes
     */
    boolean hasUnsavedChanges();

    /**
     * Returns the currently opened file
     */
    File getCurrentFile();

    /**
     * Cleanup when closing
     */
    void dispose();

    void gotoDestination(EditorDestination<?> destination);

    void addOnUnsavedChangesListener(Consumer<Boolean> listener);
}
