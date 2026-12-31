package org.rawedit.unitseditor.components.editors.unit;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.form.ObjectList;

import java.util.List;
import java.util.ResourceBundle;

/**
 * The hardpoints of the shown unit with everything that can be done with them.
 */
public final class HardpointPanel extends VBox {

    /** Index of the entry for the weapon of the unit itself, which is no hardpoint of its own. */
    public static final int IN_UNIT = -2;

    /** What the editor does. */
    public interface Actions {

        void create();

        void createSeveral();

        /** Copies the value of a tag into another one in all selected hardpoints. */
        void copyTag();

        /** Takes the selected hardpoints away from the unit; they stay in their files. */
        void remove();
    }

    public final ObjectList list;
    private final Label unit = new Label();
    private final Button copy;
    private final Button remove;

    public HardpointPanel(ResourceBundle texts, Actions actions) {
        getStyleClass().add("object-list");
        list = new ObjectList(texts.getString("hardpoints.search"), true);
        VBox.setVgrow(list, Priority.ALWAYS);
        copy = EditorUi.iconButton("content_copy", texts.getString("hardpoints.copy"), actions::copyTag);
        remove = EditorUi.iconButton("delete", texts.getString("hardpoints.remove"), actions::remove);
        unit.getStyleClass().add("form-note");
        unit.setMinWidth(0);
        HBox bar = new HBox(2, unit, EditorUi.spacer(),
                EditorUi.iconButton("add", texts.getString("hardpoints.create"), actions::create),
                EditorUi.iconButton("add_several", texts.getString("hardpoints.create_several"),
                        actions::createSeveral), copy, remove);
        bar.getStyleClass().add("hardpoint-bar");
        getChildren().addAll(bar, list);
        updateButtons();
    }

    public void show(String unitName, List<ObjectList.Item> hardpoints) {
        unit.setText(unitName);
        list.show(hardpoints);
        updateButtons();
    }

    public void updateButtons() {
        boolean none = list.selected().stream().allMatch(i -> i.index() == IN_UNIT);
        copy.setDisable(none);
        remove.setDisable(none);
    }
}
