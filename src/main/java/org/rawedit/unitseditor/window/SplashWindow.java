package org.rawedit.unitseditor.window;

import javafx.application.Platform;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.logging.LoggingType;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.ArrayUtil;

import java.io.File;
import java.util.List;
import java.util.Queue;

public class SplashWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/splash_window.fxml";
    public static final String TITLE = "Units Editor";

    private static final String KEY_DEMO = "--demo";
    private static final String KEY_OPEN_PROJECT = "--open";

    private static final Logger log = Logger.getClientInstance();


    private String lastProject;
    private boolean startupComplete = false;

    // Args --
    private boolean demo = false;
    private String openPath = null;

    private void load() {
        // Load Settings
        SettingsManager settingsManager = SettingsManager.getInstance();
        lastProject = settingsManager.getGlobal().getString(ProgramSettings.KEY_LAST_OPEN_PROJECT);
        startupComplete = settingsManager.getGlobal().getBool(ProgramSettings.KEY_STARTUP_COMPLETE);
    }

    private void openNextWindow() {
        // The splash screen stays until the next window is there
        if (demo) {
            new WindowBuilder()
                    .setLayoutFile(DemoWindow.LAYOUT)
                    .setTitle(DemoWindow.TITLE)
                    .setMinHeight(720).setMinWidth(1280)
                    .create();
        } else if (!startupComplete) {
            new WindowBuilder()
                    .setLayoutFile(WelcomeWindow.LAYOUT)
                    .setTitle(WelcomeWindow.TITLE)
                    .setResourceBundle(WelcomeWindow.BUNDLE)
                    .setCustomTitleBar(true)
                    .setMinHeight(600).setMinWidth(640)
                    .create();
        } else {
            String path = openPath != null ? openPath : lastProject;
            // The mod may have been moved or deleted since
            if (path != null && new File(path).isDirectory()) ProjectWindows.open(path);
            else ProjectWindows.showChooser();
        }
        hideWindow();
    }

    @Override
    public void putArguments(Queue<Object> args) {
        super.putArguments(args);
        if (!args.isEmpty()) {
            Object list = args.poll();
            List<String> argList = ArrayUtil.castListTo(list, String.class);
            demo = argList.contains(KEY_DEMO);
            int openIndex = argList.indexOf(KEY_OPEN_PROJECT);
            if (openIndex > -1 && openIndex + 1 < argList.size()) {
                openPath = argList.get(openIndex + 1);
            }
            boolean debug = argList.contains("--debug");
            Logger.shouldPrint(LoggingType.DEBUG, debug);
        }
    }

    @Override
    public void windowOpened() {
        super.windowOpened();
        new Thread(() -> {
            load();
            Platform.runLater(this::openNextWindow);
        }, "Start Thread").start();
    }
}
