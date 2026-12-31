package org.rawedit.unitseditor.editor;

import javafx.scene.Node;
import org.fxmisc.richtext.CodeArea;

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

    /**
     * Opens the search inside the editor, if it has one.
     *
     * @param replace whether found text is to be replaced
     */
    default void find(boolean replace) {
    }

    /** Whether {@link #find} does something. */
    default boolean canFind(boolean replace) {
        return codeArea() != null && (!replace || codeArea().isEditable());
    }

    default boolean canUndo() {
        return codeArea() != null && codeArea().isUndoAvailable();
    }

    default boolean canRedo() {
        return codeArea() != null && codeArea().isRedoAvailable();
    }

    default void undo() {
        if (codeArea() != null) codeArea().undo();
    }

    default void redo() {
        if (codeArea() != null) codeArea().redo();
    }

    /** Called each time the tab of this editor comes to the front. Other editors may have changed what it refers to. */
    default void shown() {
    }

    default SidebarItem[] sidebarItems() {
        return new SidebarItem[0];
    }

    default Node[] bottomBarItems() {
        return new Node[0];
    }

    /**
     * The text of this editor, or {@code null} if it is not a text editor or shows a form at the moment
     */
    default CodeArea codeArea() {
        return null;
    }

    /**
     * Switches to the text if the editor has several views.
     *
     * @return {@code false} if that would lose changes
     */
    default boolean showText() {
        return true;
    }

    /**
     * Called after a localized text was changed somewhere else
     */
    default void textChanged(String language, String key) {
    }

    /**
     * Checks if there are unsaved changes
     */
    boolean hasUnsavedChanges();

    /**
     * Looks for problems again although the text is the same, because other files or the settings have changed.
     */
    default void recheck() {
    }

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
