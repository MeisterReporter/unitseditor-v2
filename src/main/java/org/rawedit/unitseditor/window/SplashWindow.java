package org.rawedit.unitseditor.window;

import javafx.application.Platform;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.util.List;

public class SplashWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/splash_window.fxml";
    public static final String TITLE = "Units Editor";

    private static final Logger log = Logger.getClientInstance();

    private final int minimumDisplayTimeMillis = 500; // Was 2500

    private List<String> recentProjects;
    private String lastProject;
    private boolean startupComplete = false;

    private void load() {
        // Load Settings
        SettingsManager settingsManager = SettingsManager.getInstance();
        recentProjects = settingsManager.getGlobal()
                .getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class);
        lastProject = settingsManager.getGlobal().getString(ProgramSettings.KEY_LAST_OPEN_PROJECT);
        startupComplete = settingsManager.getGlobal().getBool(ProgramSettings.KEY_STARTUP_COMPLETE);
    }

    private void openNextWindow() {
        hideWindow();
        // Decide which window to launch
        if (!startupComplete) {
            // Launch Welcome Screen
            new WindowBuilder()
                    .setLayoutFile(WelcomeWindow.LAYOUT)
                    .setTitle(WelcomeWindow.TITLE)
                    .setResourceBundle(WelcomeWindow.BUNDLE)
                    .setCustomTitleBar(true)
                    .setMinHeight(460).setMinWidth(460)
                    .create();
        } else if (lastProject == null) {
            // Launch Recent Project Screen
            new WindowBuilder()
                    .setLayoutFile(RecentProjectsWindow.LAYOUT)
                    .setTitle(RecentProjectsWindow.TITLE)
                    .setResourceBundle(RecentProjectsWindow.BUNDLE)
                    .setCustomTitleBar(true)
                    .setMinHeight(460).setMinWidth(600)
                    .create();
        } else {
            // Launch Main Application
            new WindowBuilder()
                    .setLayoutFile(MainWindow.LAYOUT)
                    .setTitle(MainWindow.TITLE)
                    .setResourceBundle(MainWindow.BUNDLE)
                    .setMinHeight(720).setMinWidth(1280)
                    .setArgs(lastProject)
                    .create();
        }
    }

    @Override
    public void windowOpened() {
        super.windowOpened();
        new Thread(() -> {
            long startTime = System.currentTimeMillis();
            load();
            // Ensure minimum display time
            long elapsedTime = System.currentTimeMillis() - startTime;
            if (elapsedTime < minimumDisplayTimeMillis) {
                long timeToWait = minimumDisplayTimeMillis - elapsedTime;
                try {
                    Thread.sleep(timeToWait);
                } catch (InterruptedException e) {
                    log.error(e);
                }
            }
            Platform.runLater(this::openNextWindow);
        }, "Start Thread").start();
    }
}
