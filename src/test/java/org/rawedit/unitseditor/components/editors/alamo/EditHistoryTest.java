package org.rawedit.unitseditor.components.editors.alamo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EditHistoryTest {

    private final EditHistory history = new EditHistory();
    private int value = 0;

    private void set(Object key, int newValue) {
        history.change(key, value, newValue, changed -> value = changed);
    }

    @Test
    void undoAndRedo() {
        set(null, 1);
        set(null, 2);
        history.undo();
        assertEquals(1, value);
        history.redo();
        assertEquals(2, value);
        assertFalse(history.canRedo());
    }

    @Test
    void quickChangesOfOneValueAreUndoneTogether() {
        set("a", 1);
        set("a", 2);
        set("b", 3);
        history.undo();
        assertEquals(2, value);
        history.undo();
        assertEquals(0, value);
        assertFalse(history.canUndo());
    }

    @Test
    void savedStateIsFoundAgain() {
        assertFalse(history.isDirty());
        set("a", 1);
        history.markSaved();
        // Must not be merged with the edit that was saved
        set("a", 2);
        assertTrue(history.isDirty());
        history.undo();
        assertEquals(1, value);
        assertFalse(history.isDirty());
        history.undo();
        assertTrue(history.isDirty());
        // The saved state is lost now
        set(null, 5);
        assertTrue(history.isDirty());
    }

    @Test
    void sameValueIsNoEdit() {
        set(null, 0);
        assertFalse(history.canUndo());
    }
}
