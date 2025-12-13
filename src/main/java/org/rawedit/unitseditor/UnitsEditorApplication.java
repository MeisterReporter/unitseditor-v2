package org.rawedit.unitseditor;

import javafx.application.Application;
import javafx.stage.Stage;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.window.DemoWindow;
import org.rawedit.unitseditor.window.MainWindow;

public class UnitsEditorApplication extends Application {

    @Override
    public void start(Stage stage) {
        // Apply Theme - Removed maybe needed later if a light theme is added
        /*String path = "/org/rawedit/unitseditor/assets/css/islands-%s.css";
        String theme = "light";
        String fullPath = String.format(path, theme);
        WindowBuilder.DEFAULT_CSS = fullPath;
        DialogBuilder.DEFAULT_CSS = fullPath;*/
        // Application.setUserAgentStylesheet(Application.STYLESHEET_MODENA);
        new WindowBuilder()
                .setLayoutFile(MainWindow.LAYOUT)
                .setTitle(MainWindow.TITLE)
                .setMinHeight(720).setMinWidth(1280)
                .create();
    }
}
