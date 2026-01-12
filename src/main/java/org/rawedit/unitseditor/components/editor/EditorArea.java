package org.rawedit.unitseditor.components.editor;

import javafx.scene.control.TabPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorFactory;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class EditorArea extends TabPane {

    private static final Logger log = Logger.getClientInstance();

    private final Map<File, EditorTab> openTabs = new HashMap<>();

    public EditorArea() {
        setTabClosingPolicy(TabClosingPolicy.ALL_TABS);
        getStyleClass().add("no-padding");
        setOnKeyPressed(this::handleKeyPressed);
    }

    private void handleKeyPressed(KeyEvent keyEvent) {
        // Note: Keys not handled by child editors can be handled here, if something does not work its probably
        //       because the child editor is consuming the event.

        // Save All (Ctrl+Shift+S)
        if (keyEvent.isControlDown() && keyEvent.isShiftDown() && keyEvent.getCode().equals(KeyCode.S)) {
            saveAll();
            return;
        }
        // Save (Ctrl+S)
        if (keyEvent.isControlDown() && keyEvent.getCode().equals(KeyCode.S)) {
            saveCurrentFile();
            return;
        }
    }

    // --------------------
    // Component Methods --
    // --------------------

    public void openFile(File file) {
        if (openTabs.containsKey(file)) {
            getSelectionModel().select(openTabs.get(file));
            return;
        }

        Editor editor = new EditorFactory(file).build();
        // TODO: Inform user if editor is null
        if (editor == null) {
            log.error("No suitable editor found for file: " + file.getAbsolutePath());
            return;
        }
        editor.loadFile(file);

        EditorTab tab = new EditorTab(file, editor);
        tab.setOnClosed(event -> {
            openTabs.remove(file);
            editor.dispose();
        });

        tab.updateUnsaved(editor.hasUnsavedChanges());

        openTabs.put(file, tab);
        getTabs().add(tab);
        getSelectionModel().select(tab);
    }

    public void saveCurrentFile() {
        EditorTab currentTab = (EditorTab) getSelectionModel().getSelectedItem();
        if (currentTab != null) {
            Editor editor = currentTab.getEditor();
            editor.save();
            currentTab.updateUnsaved(editor.hasUnsavedChanges());
        }
    }

    public void saveAll() {
        for (EditorTab tab : openTabs.values()) {
            Editor editor = tab.getEditor();
            editor.save();
            tab.updateUnsaved(editor.hasUnsavedChanges());
        }
    }

    public void closeAll() {
        for (EditorTab tab : openTabs.values()) {
            tab.getEditor().dispose();
        }
        openTabs.clear();
        getTabs().clear();
    }

    public boolean hasUnsavedChanges() {
        return openTabs.values().stream().anyMatch(tab -> tab.getEditor().hasUnsavedChanges());
    }

    public Map<File, EditorTab> getOpenTabs() {
        return openTabs;
    }
}
