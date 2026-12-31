package org.rawedit.unitseditor.components.editors.alamo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Remembers the edits of an editor for undo and redo, and knows whether the file on disk is still up to date.
 */
public final class EditHistory {

    /**
     * Edits of the same value within this time count as one, e.g. while a point is being dragged.
     */
    private static final long MERGE_NANOS = 800_000_000L;

    private record Edit(Object key, Runnable redo, Runnable undo) {
    }

    private final List<Edit> edits = new ArrayList<>();
    private int position = 0;
    /**
     * Position at which the file was saved, -1 if undo and redo cannot get there anymore.
     */
    private int savedPosition = 0;
    private long lastEdit = 0;

    private Runnable onChanged = () -> {
    };
    private Runnable onReverted = () -> {
    };

    /**
     * @param onChanged runs after every edit, undo, redo and save
     */
    public void setOnChanged(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    /**
     * @param onReverted runs after an undo or redo, when the controls show old values
     */
    public void setOnReverted(Runnable onReverted) {
        this.onReverted = onReverted;
    }

    /**
     * Changes a single value. Nothing happens if it stays the same.
     *
     * @param key identifies the value, so that quick changes of it are undone together. Null keeps them apart.
     */
    public <T> void change(Object key, T oldValue, T newValue, Consumer<T> setter) {
        if (Objects.deepEquals(oldValue, newValue)) return;
        perform(key, () -> setter.accept(newValue), () -> setter.accept(oldValue));
    }

    /**
     * Makes an edit and remembers it.
     *
     * @param key see {@link #change}
     */
    public void perform(Object key, Runnable redo, Runnable undo) {
        redo.run();
        if (savedPosition > position) savedPosition = -1;
        edits.subList(position, edits.size()).clear();

        long now = System.nanoTime();
        boolean merge = key != null && position > 0 && position != savedPosition
                && key.equals(edits.getLast().key()) && now - lastEdit < MERGE_NANOS;
        if (merge) {
            edits.set(position - 1, new Edit(key, redo, edits.getLast().undo()));
        } else {
            edits.add(new Edit(key, redo, undo));
            position++;
        }
        lastEdit = now;
        onChanged.run();
    }

    public void undo() {
        if (!canUndo()) return;
        edits.get(--position).undo().run();
        afterRevert();
    }

    public void redo() {
        if (!canRedo()) return;
        edits.get(position++).redo().run();
        afterRevert();
    }

    private void afterRevert() {
        lastEdit = 0;
        onReverted.run();
        onChanged.run();
    }

    public boolean canUndo() {
        return position > 0;
    }

    public boolean canRedo() {
        return position < edits.size();
    }

    public void markSaved() {
        savedPosition = position;
        onChanged.run();
    }

    /**
     * Whether there is anything that was not saved.
     */
    public boolean isDirty() {
        return position != savedPosition;
    }

    public void clear() {
        edits.clear();
        position = 0;
        savedPosition = 0;
        onChanged.run();
    }
}
