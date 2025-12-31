package org.rawedit.unitseditor.window;

import javafx.fxml.FXML;
import javafx.scene.control.SplitPane;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.unitseditor.components.ProgressNotificationCenter;
import org.rawedit.unitseditor.components.ProjectExplorer;

import java.io.File;

public class MainWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String TITLE = "Units Editor";

    @FXML
    private SplitPane main;
    @FXML
    private ProjectExplorer projectExplorer;
    @FXML
    private ProgressNotificationCenter progressCenter;

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Debug the window with ScenicView
        // ScenicView.show(scene);
        projectExplorer.setRootDirectory(new File(
                "E:\\SteamLibrary\\steamapps\\common\\Star Wars Empire at War\\corruption\\Mods\\RAWEdit\\Data"));
    }
}
