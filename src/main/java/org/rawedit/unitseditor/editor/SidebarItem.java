package org.rawedit.unitseditor.editor;

import javafx.scene.Node;
import javafx.scene.control.ToggleButton;

public record SidebarItem(ToggleButton button, Node content, boolean side) {

    public static final boolean LEFT = true;
    public static final boolean RIGHT = false;

    public SidebarItem(ToggleButton button, Node content, boolean side) {
        this.button = button;
        this.content = content;
        this.side = side;
        this.content.setVisible(false);
    }

}
