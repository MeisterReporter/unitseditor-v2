package org.rawedit.unitseditor.components.editors.form;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import java.util.Locale;

/**
 * Yes or no. Neither is selected as long as the tag is not set.
 */
final class BoolControl extends FieldControl {

    private final ToggleButton yes = new ToggleButton(text("value.yes"));
    private final ToggleButton no = new ToggleButton(text("value.no"));
    private final Label note = new Label();
    private final HBox box = new HBox(yes, no, note);

    BoolControl(FormActions actions, Field field) {
        super(actions, field);
        box.getStyleClass().add("form-switch");
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMaxHeight(Region.USE_PREF_SIZE);
        yes.setMinWidth(Region.USE_PREF_SIZE);
        no.setMinWidth(Region.USE_PREF_SIZE);
        yes.getStyleClass().add("first");
        no.getStyleClass().add("last");
        note.getStyleClass().add("form-note");
        yes.setOnAction(event -> choose(true));
        no.setOnAction(event -> choose(false));
        update();
    }

    private void choose(boolean value) {
        // A click on the selected one would deselect it
        yes.setSelected(value);
        no.setSelected(!value);
        // In the way the file writes it
        String old = field.set() ? field.value().toLowerCase(Locale.ROOT) : "";
        boolean trueFalse = old.equals("true") || old.equals("false");
        if (field.set() && isYes(old) == value && !old.isEmpty()) return;
        actions.set(field, trueFalse ? value ? "True" : "False" : value ? "Yes" : "No");
    }

    private static boolean isYes(String value) {
        return value.equalsIgnoreCase("yes") || value.equalsIgnoreCase("true");
    }

    @Override
    protected void update() {
        String value = field.value();
        yes.setSelected(!value.isEmpty() && isYes(value));
        no.setSelected(!value.isEmpty() && !isYes(value));
        note.setText(prompt());
    }

    @Override
    Region node() {
        return box;
    }

    @Override
    void focus() {
        (no.isSelected() ? no : yes).requestFocus();
    }
}
