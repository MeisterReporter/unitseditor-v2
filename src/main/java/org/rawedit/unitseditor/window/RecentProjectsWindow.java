package org.rawedit.unitseditor.window;

import javafx.fxml.FXML;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.unitseditor.components.IslandsTitleBar;

public class RecentProjectsWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/recent_projects_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/recent_projects";
    public static final String TITLE = "Projects";

    @FXML
    private VBox root;

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Setup resize handler and title bar
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 600, 460, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        new IslandsTitleBar.Builder(root, stage)
                .setTitle(TITLE)
                .enableMaximize(false)
                .install();
    }
}
