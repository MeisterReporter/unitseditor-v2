package org.rawedit.unitseditor.components.editors;

import javafx.event.Event;
import javafx.scene.control.Tab;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editor.EditorTab;

import java.io.File;

/**
 * The view of files no editor was found for: their bytes, with the choice to open them as text in the same place.
 */
public class UnsupportedEditor extends HexViewer {

    public UnsupportedEditor(EditorTab tab) {
        setOnOpenAsText(() -> openAsText(tab));
    }

    private void openAsText(Tab tab) {
        File file = getCurrentFile();
        // The file can only have one tab
        if (tab.getTabPane() != null) {
            tab.getTabPane().getTabs().remove(tab);
        }
        if (tab.getOnClosed() != null) {
            tab.getOnClosed().handle(new Event(Tab.CLOSED_EVENT));
        }
        Instance.forceOpenEditor(file, "txt");
    }
}
