package org.rawedit.unitseditor.agent;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * The documents of the project as an assistant sees them: with the unsaved changes of open editors, and with edits that
 * appear in the editor, where the user sees them and can undo them.
 */
public interface Workspace {

    /** The current text of a file, from its editor if it is open there. */
    String read(File file) throws IOException;

    /**
     * Replaces a part of a text file in its editor, which is opened if necessary. The file on disk does not change
     * before it is saved.
     *
     * @param expected the whole text the offsets belong to; the edit fails if the document has changed since
     */
    void replace(File file, String expected, int start, int end, String text) throws IOException;

    /** Saves an open file. */
    void save(File file) throws IOException;

    /** Shows a file in its editor. */
    void open(File file, int line) throws IOException;

    /** Opens the localization editor's data after an entry changed. */
    void textChanged(String language, String key);

    /** The file the user is looking at, or {@code null}. */
    File current();

    /** The text the user has selected, or an empty string. */
    String selection();

    /** The line of the cursor in the current file, or -1. */
    int line();

    List<File> openFiles();

    boolean unsaved(File file);
}
