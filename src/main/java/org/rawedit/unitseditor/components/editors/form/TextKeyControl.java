package org.rawedit.unitseditor.components.editors.form;

import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * A key of the localized texts and below it the text itself.
 */
final class TextKeyControl extends FieldControl {

    private final TextControl key;
    private final TranslationInput text;
    private final VBox box;

    TextKeyControl(FormActions actions, Field field) {
        super(actions, field);
        key = new TextControl(actions, field);
        text = new TranslationInput(actions);
        box = new VBox(4, key.node(), text);
        update();
    }

    @Override
    protected void update() {
        key.show(field);
        text.show(field.value().isEmpty() && field.inherited() != null ? field.inherited().value() : field.value(),
                !field.value().isEmpty());
    }

    @Override
    Region node() {
        return box;
    }

    @Override
    void focus() {
        key.focus();
    }
}
