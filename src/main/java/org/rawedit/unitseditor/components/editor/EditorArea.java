package org.rawedit.unitseditor.components.editor;

import javafx.application.Platform;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.fxmisc.richtext.CodeArea;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.UnsupportedEditor;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorFactory;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EditorArea extends TabPane {

    private static final Logger log = Logger.getClientInstance();

    private final Map<File, EditorTab> openTabs = new HashMap<>();

    public EditorArea() {
        setTabClosingPolicy(TabClosingPolicy.ALL_TABS);
        setTabDragPolicy(TabDragPolicy.REORDER);
        getStyleClass().add("no-padding");
        setOnKeyPressed(this::handleKeyPressed);
    }

    private void handleKeyPressed(KeyEvent keyEvent) {
        // AltGr is Ctrl and Alt on Windows
        if (keyEvent.isAltDown()) return;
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

    public Editor openFile(File file) {
        if (openTabs.containsKey(file)) {
            getSelectionModel().select(openTabs.get(file));
            Editor open = openTabs.get(file).getEditor();
            if (open != null && open.codeArea() != null) open.codeArea().requestFocus();
            return open;
        }

        Editor editor = new EditorFactory(file).build();
        // Inform user if no valid editor was found
        if (editor == null) {
            EditorTab tab = new EditorTab(file, null);
            UnsupportedEditor unsupported = new UnsupportedEditor(tab);
            unsupported.loadFile(file);
            tab.setEditor(unsupported);
            tab.setOnClosed(event -> {
                openTabs.remove(file);
                unsupported.dispose();
            });

            openTabs.put(file, tab);
            getTabs().add(tab);
            getSelectionModel().select(tab);

            log.debug("No suitable editor found for file: " + file.getAbsolutePath());
            return null;
        }
        editor.loadFile(file);

        addEditor(editor);
        return editor;
    }

    public void addEditor(Editor editor) {
        if (editor.getCurrentFile() == null) {
            throw new IllegalStateException(
                    "If an editor gets added manually it must have a file associated with it. " +
                            "Call Editor#load before adding it to the editor area.");
        }
        EditorTab tab = new EditorTab(editor.getCurrentFile(), editor);
        tab.setOnClosed(event -> {
            // The file may have been saved under another name
            openTabs.values().remove(tab);
            editor.dispose();
        });

        tab.updateUnsaved(editor.hasUnsavedChanges());

        openTabs.put(editor.getCurrentFile(), tab);
        getTabs().add(tab);
        getSelectionModel().select(tab);
    }

    /** Called after an editor was saved under another name. */
    void fileChanged(Editor editor) {
        for (EditorTab tab : List.copyOf(openTabs.values())) {
            if (tab.getEditor() != editor) continue;
            openTabs.values().remove(tab);
            // The other file may be open as well, and would now show an old state
            EditorTab old = openTabs.put(editor.getCurrentFile(), tab);
            if (old != null) {
                old.getEditor().dispose();
                getTabs().remove(old);
            }
            tab.setFile(editor.getCurrentFile());
        }
    }

    /** Puts the file of a tab into the mod and shows it instead. */
    void copyToMod(EditorTab tab) {
        if (tab.getEditor().hasUnsavedChanges()) {
            tab.getEditor().save();
            return;
        }
        File copy = GameFiles.copyToMod(GameFiles.locationOf(tab.getFile()));
        if (copy == null) return;
        openTabs.values().remove(tab);
        getTabs().remove(tab);
        tab.getEditor().dispose();
        Instance.openEditor(copy, -1, -1);
    }

    /**
     * Shows the new content of open files that another program has changed. Unsaved changes are kept until the user
     * decides.
     */
    public void filesChanged(List<File> files) {
        for (EditorTab tab : List.copyOf(openTabs.values())) {
            if (!files.contains(tab.getFile()) || !tab.isOutdated()) continue;
            if (tab.getEditor().hasUnsavedChanges()) tab.showConflict();
            else reload(tab);
        }
    }

    /** Opens the file of a tab again, in the same place. */
    void reload(EditorTab tab) {
        CodeArea old = tab.getEditor().codeArea();
        int caret = old == null ? 0 : old.getCaretPosition();
        double scroll = old == null ? 0 : old.getEstimatedScrollY();
        Tab front = getSelectionModel().getSelectedItem();
        int index = getTabs().indexOf(tab);
        openTabs.values().remove(tab);
        openFile(tab.getFile());
        // Opened at the end and in front
        EditorTab opened = openTabs.get(tab.getFile());
        getTabs().remove(opened);
        getTabs().set(index, opened);
        getSelectionModel().select(front == tab ? opened : front);
        tab.getEditor().dispose();
        CodeArea area = opened.getEditor().codeArea();
        if (area == null || old == null) return;
        area.moveTo(Math.min(caret, area.getLength()));
        Platform.runLater(() -> area.scrollYToPixel(scroll));
    }

    /** The editor in front, or null. */
    public Editor currentEditor() {
        return getSelectionModel().getSelectedItem() instanceof EditorTab tab ? tab.getEditor() : null;
    }

    public void saveCurrentFile() {
        if (!(getSelectionModel().getSelectedItem() instanceof EditorTab tab) || tab.getEditor() == null) return;
        tab.getEditor().save();
        tab.updateUnsaved(tab.getEditor().hasUnsavedChanges());
    }

    /**
     * Asks for every editor with unsaved changes.
     *
     * @return whether all can be closed
     */
    public boolean confirmCloseAll() {
        for (Tab tab : List.copyOf(getTabs())) {
            if (tab instanceof EditorTab editorTab && !editorTab.confirmClose()) return false;
        }
        return true;
    }

    public void saveAll() {
        for (EditorTab tab : List.copyOf(openTabs.values())) {
            Editor editor = tab.getEditor();
            if (editor == null || !editor.hasUnsavedChanges()) continue;
            editor.save();
            tab.updateUnsaved(editor.hasUnsavedChanges());
        }
    }

    /** Lets all open editors look for problems again. */
    public void recheck() {
        for (EditorTab tab : List.copyOf(openTabs.values())) if (tab.getEditor() != null) tab.getEditor().recheck();
    }

    /** Closes a tab without asking. */
    public void close(EditorTab tab) {
        openTabs.values().remove(tab);
        getTabs().remove(tab);
        if (tab.getEditor() != null) tab.getEditor().dispose();
    }

    public void closeAll() {
        for (EditorTab tab : List.copyOf(openTabs.values())) {
            if (tab.getEditor() != null) tab.getEditor().dispose();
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
