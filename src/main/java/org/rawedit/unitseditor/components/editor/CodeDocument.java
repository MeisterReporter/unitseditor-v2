package org.rawedit.unitseditor.components.editor;

import javafx.application.Platform;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.util.file.TextFile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The file behind a code editor: loads and saves it with its encoding and line ends, knows whether it was changed and
 * moves the cursor to a place in it.
 */
public final class CodeDocument {

    private static final Logger log = Logger.getClientInstance();

    private final CodeArea area;
    private final List<Consumer<Boolean>> dirtyListeners = new ArrayList<>();

    private File file;
    private TextFile content;
    private boolean dirty;
    /** Set once the area was laid out; before that it cannot scroll to a line. */
    private boolean shown;
    private int line;
    private int column;

    public CodeDocument(CodeArea area) {
        this.area = area;
        // Undoing every change since the last save makes the file unchanged again
        area.plainTextChanges().subscribe(change -> setDirty(true));
        area.getUndoManager().atMarkedPositionProperty().addListener((obs, was, marked) -> {
            if (marked != null && (Boolean) marked) setDirty(false);
        });
    }

    /** Loads a file. Loading the same one again keeps the cursor where it is. */
    public void load(File file) {
        boolean again = file.equals(this.file) && shown;
        if (again) {
            line = area.getCurrentParagraph();
            column = area.getCaretColumn();
        }
        this.file = file;
        try {
            content = TextFile.read(file);
        } catch (IOException e) {
            content = null;
            log.error("Failed to load file: " + file.getAbsolutePath());
            log.error(e);
        }
        area.replaceText(content == null ? unreadable(file) : content.text());
        area.setEditable(content != null);
        // Otherwise the first undo would empty the file
        area.getUndoManager().forgetHistory();
        area.getUndoManager().mark();
        setDirty(false);
        Platform.runLater(() -> Platform.runLater(() -> {
            shown = true;
            show(line, column);
            if (!again) area.requestFocus();
        }));
    }

    private static String unreadable(File file) {
        return file.getName() + " could not be read.";
    }

    public boolean save() {
        if (file == null || content == null) return false;
        TextFile changed = content.with(area.getText());
        try {
            changed.write(file);
        } catch (IOException e) {
            log.error("Failed to save file: " + file.getAbsolutePath());
            log.error(e);
            return false;
        }
        content = changed;
        area.getUndoManager().mark();
        setDirty(false);
        return true;
    }

    public void saveAs(File file) {
        if (file == null) return;
        this.file = file;
        save();
    }

    public File file() {
        return file;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void addDirtyListener(Consumer<Boolean> listener) {
        if (listener != null) dirtyListeners.add(listener);
    }

    private void setDirty(boolean dirty) {
        if (this.dirty == dirty) return;
        this.dirty = dirty;
        dirtyListeners.forEach(l -> l.accept(dirty));
    }

    /** Goes to {@code {line, column}}, both optional, the line counted from 1. */
    public void goTo(EditorDestination<?> destination) {
        if (destination == null || !destination.is(Integer[].class)) return;
        Integer[] place = (Integer[]) destination.get();
        if (place.length == 0) return;
        show(place[0] - 1, place.length > 1 ? place[1] : 0);
    }

    private void show(int line, int column) {
        this.line = line;
        this.column = column;
        if (!shown) return;
        int paragraph = Math.clamp(line, 0, area.getParagraphs().size() - 1);
        area.moveTo(paragraph, Math.clamp(column, 0, area.getParagraphLength(paragraph)));
        // In the middle there is something to see around the line
        area.showParagraphAtCenter(paragraph);
        area.requestFollowCaret();
    }

    public void dispose() {
        file = null;
        content = null;
        area.dispose();
    }
}
