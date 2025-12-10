package org.rawedit.unitseditor;

import javafx.application.Application;
import javafx.stage.Stage;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.window.MainWindow;
import org.scenicview.ScenicView;

public class UnitsEditorApplication extends Application {

    @Override
    public void start(Stage stage) {
        // Application.setUserAgentStylesheet(Application.STYLESHEET_MODENA);
        new WindowBuilder()
                .setLayoutFile(MainWindow.LAYOUT)
                .setTitle(MainWindow.TITLE)
                .setMinHeight(720).setMinWidth(1280)
                .create();
    }
}
