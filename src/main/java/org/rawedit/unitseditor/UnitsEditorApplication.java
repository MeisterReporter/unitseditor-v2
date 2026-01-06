package org.rawedit.unitseditor;

import javafx.application.Application;
import javafx.stage.Stage;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.window.SplashWindow;

public class UnitsEditorApplication extends Application {

    @Override
    public void start(Stage stage) {
        // Apply Theme -> Removed. Maybe needed later if a light theme is added.
        /*String path = "/org/rawedit/unitseditor/assets/css/islands-%s.css";
        String theme = "light";
        String fullPath = String.format(path, theme);
        WindowBuilder.DEFAULT_CSS = fullPath;
        DialogBuilder.DEFAULT_CSS = fullPath;*/
        // Application.setUserAgentStylesheet(Application.STYLESHEET_MODENA);

        WindowBuilder.ICON_PATH = "/org/rawedit/unitseditor/assets/logo.png";
        new WindowBuilder()
                .setLayoutFile(SplashWindow.LAYOUT)
                .setTitle(SplashWindow.TITLE)
                .setMinHeight(400).setMinWidth(640)
                .setCustomTitleBar(true)
                .setArgs(getParameters().getRaw())
                .create();
    }
}
