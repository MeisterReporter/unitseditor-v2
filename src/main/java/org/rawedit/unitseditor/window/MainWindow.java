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
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;
import org.rawedit.unitseditor.data.Project;

import java.io.File;
import java.io.IOException;
import java.util.Queue;

public class MainWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/main";
    public static final String TITLE = "Units Editor";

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
        Instance.loadResources();
        projectExplorer.setRootDirectory(Instance.project.data());
        projectExplorer.setContextMenuSupplier(this::createProjectExplorerContextMenu);
        projectExplorerButton.setSelected(projectExplorer.isVisible());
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
                    // TODO: Open File
                }
            });
            menu.getItems().add(openItem);
        }

        MenuItem revealItem = new MenuItem("Reveal in Explorer");
        revealItem.setOnAction(e -> {
            if (selected != null) {
                revealInExplorer(selected.getValue().file());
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

    private void revealInExplorer(File file) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            ProcessBuilder pb;
            if (os.contains("win")) {
                pb = new ProcessBuilder("explorer.exe", "/select,'%s'".formatted(file.getAbsolutePath()));
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("open", "-R", "'%s'".formatted(file.getAbsolutePath()));
            } else {
                pb = new ProcessBuilder("xdg-open", "'%s'".formatted(file.getParentFile().getAbsolutePath()));
            }
            pb.start();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
