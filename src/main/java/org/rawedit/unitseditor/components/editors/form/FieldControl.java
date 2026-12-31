package org.rawedit.unitseditor.components.editors.form;

import javafx.scene.layout.Region;

/**
 * Shows and edits the value of one tag. A control writes each change at once, and never one that the user did not make.
 */
abstract class FieldControl {

    protected final FormActions actions;
    protected Field field;

    protected FieldControl(FormActions actions, Field field) {
        this.actions = actions;
        this.field = field;
    }

    static FieldControl of(FormActions actions, Field field) {
        return switch (field.kind()) {
            case BOOL -> new BoolControl(actions, field);
            case LIST -> new ListControl(actions, field);
            case TEXT_KEY -> new TextKeyControl(actions, field);
            case TEXT_KEYS -> new TextKeysControl(actions, field);
            case BLOCK -> throw new IllegalArgumentException("A block has fields of its own");
            default -> new TextControl(actions, field);
        };
    }

    abstract Region node();

    /** Shows the current value without writing it. */
    void show(Field field) {
        this.field = field;
        update();
    }

    protected abstract void update();

    /** The control that gets the focus. */
    void focus() {
        node().requestFocus();
    }

    protected String text(String key, Object... arguments) {
        String text = actions.texts().getString(key);
        return arguments.length == 0 ? text : text.formatted(arguments);
    }

    /** What an empty control says: that the objects differ, or the inherited value. */
    protected String prompt() {
        if (field.mixed()) return text("value.mixed");
        if (field.inherited() != null && !field.set()) {
            return text("value.inherited", field.inherited().value(), field.inherited().origin());
        }
        return "";
    }
}
