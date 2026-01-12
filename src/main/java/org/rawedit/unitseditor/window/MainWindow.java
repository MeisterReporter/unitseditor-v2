package org.rawedit.unitseditor.window;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.editor.Editor;

import java.io.File;
import java.util.Queue;

public class MainWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/main";
    public static final String TITLE = "Units Editor";

    private static final Logger log = Logger.getClientInstance();

    @FXML
    private SplitPane main;
    // Left Side Panel
    @FXML
    private ToggleButton projectExplorerButton;
    // Main Window
    @FXML
    private ProjectExplorer projectExplorer;
    // Status Bar
    @FXML
    private ProgressNotificationCenter progressCenter;
    @FXML
    private EditorArea tabPane;

    @Override
    public void putArguments(Queue<Object> args) {
        super.putArguments(args);
        if (!args.isEmpty()) {
            Instance.project = (Project) args.poll();
        }
    }

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Debug the window with ScenicView
        // ScenicView.show(scene);
        // Initialize Instance
        Instance.loadResources();
        Instance.addOpenEditorListener(this::openEditor);
        // Initialize UI
        projectExplorer.setRootDirectory(Instance.project.data());
        projectExplorer.setContextMenuSupplier(this::createProjectExplorerContextMenu);
        projectExplorer.setOnFileDoubleClicked(this::openFile);
        projectExplorerButton.setSelected(projectExplorer.isVisible());
        stage.setOnCloseRequest(windowEvent -> {
            tabPane.closeAll();
            if (Instance.fileWatcher != null)
                Instance.fileWatcher.stop();
        });
    }

    private void openEditor(File file, Integer[] lineColumn) {
        openFile(file);
        EditorTab tab = tabPane.getOpenTabs().get(file);
        if (tab != null) {
            Editor editor = tab.getEditor();
            if (lineColumn.length > 0) {
                int line = lineColumn[0];
                int column = lineColumn.length > 1 ? lineColumn[1] : 0;
                editor.gotoLineColumn(line, column);
            }
        }
    }

    // -----------------
    // JavaFX Actions --
    // -----------------

    @FXML
    private void collapseProjectExplorer(ActionEvent actionEvent) {
        boolean visible = projectExplorer.isVisible();
        if (visible) {
            main.getItems().removeFirst();
        } else {
            main.getItems().addFirst(projectExplorer);
            main.setDividerPosition(0, 0.3);
        }
        projectExplorer.setVisible(!visible);
        projectExplorerButton.setSelected(!visible);
    }

    @FXML
    private void toggleProjectExplorer() {
        collapseProjectExplorer(null);
    }

    // --------------------
    // Private Functions --
    // --------------------

    private ContextMenu createProjectExplorerContextMenu(TreeView<ProjectExplorer.FileTreeItem> treeView) {
        ContextMenu menu = new ContextMenu();
        final TreeItem<ProjectExplorer.FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
        boolean isDir = selected != null && selected.getValue().file().isDirectory();
        boolean isFile = selected != null && selected.getValue().file().isFile();
        boolean isData = isDir && selected.getValue().file().getName().equalsIgnoreCase("Data");
        if (!isDir) {
            MenuItem openItem = new MenuItem("Open");
            openItem.setOnAction(e -> {
                if (selected != null) {
                    // Open File
                    openFile(selected.getValue().file());
                }
            });
            menu.getItems().add(openItem);
        }

        MenuItem revealItem = new MenuItem("Reveal in Explorer");
        revealItem.setOnAction(e -> {
            if (selected != null) {
                ProjectExplorer.revealInExplorer(selected.getValue().file());
            }
        });
        menu.getItems().add(revealItem);

        if (isData) {
            MenuItem projectSettingsItem = new MenuItem("Project Settings");
            projectSettingsItem.setOnAction(e -> new WindowBuilder()
                    .setLayoutFile(ProjectSettingsWindow.LAYOUT)
                    .setTitle(ProjectSettingsWindow.TITLE)
                    .setResourceBundle(ProjectSettingsWindow.BUNDLE)
                    .setCustomTitleBar(true)
                    .setMinHeight(460).setMinWidth(600)
                    .create());
            menu.getItems().add(projectSettingsItem);
        }

        return menu;
    }

    private void openFile(File file) {
        if (!file.exists() || file.isDirectory()) return;
        System.out.println("Opening file: " + file.getAbsolutePath());
        tabPane.openFile(file);
    }
}
