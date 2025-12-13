package org.rawedit.unitseditor.window;

import org.rawedit.javafx.window.BaseWindow;

public class MainWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/main_window.fxml";
    public static final String TITLE = "Units Editor";

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Debug the window with ScenicView
        // ScenicView.show(scene);
    }
}
