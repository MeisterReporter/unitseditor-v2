package org.rawedit.unitseditor.editor;

import javafx.scene.Node;
import javafx.scene.control.ToggleButton;

public record SidebarItem(ToggleButton button, Node content, boolean side, boolean bottom) {

    public static final boolean LEFT = true;
    public static final boolean RIGHT = false;
    public static final boolean TOP = false;
    public static final boolean BOTTOM = true;

    public SidebarItem(ToggleButton button, Node content, boolean side, boolean bottom) {
        this.button = button;
        this.content = content;
        this.side = side;
        this.bottom = bottom;
        this.content.setVisible(false);
    }

    /**
     * Convenience constructor for items opening a panel on the side (top half of the sidebar), as before.
     */
    public SidebarItem(ToggleButton button, Node content, boolean side) {
        this(button, content, side, TOP);
    }

}
