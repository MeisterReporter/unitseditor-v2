package org.rawedit.unitseditor.window;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;
import org.scenicview.ScenicView;

import java.io.File;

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
    public void windowOpened() {
        super.windowOpened();
        // Debug the window with ScenicView
        // ScenicView.show(scene);
        projectExplorer.setRootDirectory(new File(
                "E:\\SteamLibrary\\steamapps\\common\\Star Wars Empire at War\\corruption\\Mods\\RAWEdit\\Data"));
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
}
