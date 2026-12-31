package org.rawedit.unitseditor;

import org.rawedit.unitseditor.settings.Language;
import javafx.application.Application;
import javafx.stage.Stage;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.os.DesktopEntryManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.window.DemoWindow;
import org.rawedit.unitseditor.window.SplashWindow;

public class UnitsEditorApplication extends Application {

    @Override
    public void start(Stage stage) {
        Language.apply();
        // Apply Theme -> Removed. Maybe needed later if a light theme is added.
        /*String path = "/org/rawedit/unitseditor/assets/css/islands-%s.css";
        String theme = "light";
        String fullPath = String.format(path, theme);
        WindowBuilder.DEFAULT_CSS = fullPath;
        DialogBuilder.DEFAULT_CSS = fullPath;*/
        // Application.setUserAgentStylesheet(Application.STYLESHEET_MODENA);

        DesktopEntryManager.APP_NAME = "Units Editor IDE";
        DesktopEntryManager.APP_ID = "org.rawedit.unitseditor.UnitsEditorApplication";
        DesktopEntryManager.APP_ICON = "/org/rawedit/unitseditor/assets/logo.png";
        // Linux Only:
        DesktopEntryManager.createDesktopEntry();
        if (DesktopEntryManager.isLinux()) {
            System.setProperty("glass.gtk.wmClass", DesktopEntryManager.APP_ID);
        }

        WindowBuilder.ICON_PATH = DesktopEntryManager.APP_ICON;
        new WindowBuilder()
                .setLayoutFile(SplashWindow.LAYOUT)
                .setTitle(SplashWindow.TITLE)
                .setMinHeight(400).setMinWidth(640)
                .setCustomTitleBar(true)
                .setArgs(getParameters().getRaw())
                .create();
    }

    @Override
    public void stop() {
        // Shared by all windows, so it lives as long as the program
        GLContext.getInstance().cleanup();
    }
}
