package org.rawedit.unitseditor.window;

import javafx.application.Platform;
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
import org.rawedit.unitseditor.components.Copilot;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;
import org.rawedit.unitseditor.components.editor.EditorArea;
import org.rawedit.unitseditor.components.editor.EditorTab;
import org.rawedit.unitseditor.components.editors.TextEditor;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.editor.Editor;
import org.scenicview.ScenicView;

import java.io.File;
import java.util.Queue;

public class MainWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/main";
    public static final String TITLE = "Units Editor";

    private static final Logger log = Logger.getClientInstance();

    private static final int DIVIDER_RECALIBRATION_DELAY = 50;

    @FXML
    private SplitPane main;
    // Left Side Panel
    @FXML
    private ToggleButton projectExplorerButton;
    // Main Window
    @FXML
    private ProjectExplorer projectExplorer;
    @FXML
    private Copilot copilot;
    // Right Side Panel
    @FXML
    private ToggleButton copilotButton;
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
        // Initialize Instance
        Instance.loadResources();
        Instance.addOpenEditorListener(this::openEditor);
        Instance.addForceOpenEditorListener(this::forceOpenEditor);
        // Initialize UI
        projectExplorer.setRootDirectory(Instance.project.data());
        projectExplorer.setContextMenuSupplier(this::createProjectExplorerContextMenu);
        projectExplorer.setOnFileDoubleClicked(this::openFile);
        projectExplorerButton.setSelected(projectExplorer.isVisible());
        copilot = new Copilot();
        copilot.setVisible(false);
        stage.setOnCloseRequest(windowEvent -> {
            tabPane.closeAll();
            if (Instance.fileWatcher != null)
                Instance.fileWatcher.stop();
        });
    }

    private void forceOpenEditor(File file, String s) {
        Editor editor = switch (s.toLowerCase()) {
            case "txt" -> {
                TextEditor textEditor = new TextEditor();
                textEditor.loadFile(file);
                yield textEditor;
            }
            default -> null;
        };
        if (editor != null)
            tabPane.addEditor(editor);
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
            double pos;
            if (main.getDividerPositions().length > 1) pos = main.getDividerPositions()[1];
            else {
                pos = -1;
            }
            main.setDividerPosition(0, 0.0);
            main.getItems().removeFirst();
            if (pos >= 0) {
                new Thread(() -> {
                    try {
                        Thread.sleep(DIVIDER_RECALIBRATION_DELAY);
                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                    Platform.runLater(() -> main.setDividerPosition(0, pos));
                }).start();
            }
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

    @FXML
    private void toggleCopilot() {
        // Open/Close copilot window here
        boolean visible = copilot.isVisible();
        if (visible) {
            double zeroDivider = main.getDividerPositions()[0];
            main.setDividerPosition(1, 1.0);
            main.getItems().removeLast();
            new Thread(() -> {
                try {
                    Thread.sleep(DIVIDER_RECALIBRATION_DELAY);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                Platform.runLater(() -> main.setDividerPosition(0, zeroDivider));
            }).start();
        } else {
            main.getItems().addLast(copilot);
            main.setDividerPosition(1, 0.7);
        }
        copilot.setVisible(!visible);
        copilotButton.setSelected(!visible);
    }

    @FXML
    private void openProgramSettings() {
        // TODO: Open program settings window here
    }

    @FXML
    private void closeProgram() {
        hideWindow();
    }

    @FXML
    private void openScenicView() {
        ScenicView.show(scene);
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
