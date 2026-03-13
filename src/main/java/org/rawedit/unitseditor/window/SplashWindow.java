package org.rawedit.unitseditor.window;

import javafx.application.Platform;
import org.rawedit.ai.rag.KnowledgeBase;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.logging.LoggingType;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.ArrayUtil;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.rawedit.unitseditor.util.file.FileWatcher;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Queue;

public class SplashWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/splash_window.fxml";
    public static final String TITLE = "Units Editor";

    private static final String KEY_DEMO = "--demo";
    private static final String KEY_OPEN_PROJECT = "--open";

    private static final Logger log = Logger.getClientInstance();

    private final int minimumDisplayTimeMillis = 500; // Was 2500

    private List<String> recentProjects;
    private String lastProject;
    private boolean startupComplete = false;

    // Args --
    private boolean demo = false;
    private String openPath = null;

    private void load() {
        // Load Settings
        SettingsManager settingsManager = SettingsManager.getInstance();
        recentProjects = settingsManager.getGlobal()
                .getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class);
        lastProject = settingsManager.getGlobal().getString(ProgramSettings.KEY_LAST_OPEN_PROJECT);
        startupComplete = settingsManager.getGlobal().getBool(ProgramSettings.KEY_STARTUP_COMPLETE);
        // Copy Documentation
        Path builtinKnowledge = Instance.knowledge.resolve(KnowledgeBase.BUILTIN_CATEGORY);
        File knowledge = builtinKnowledge.toFile();
        if (knowledge.exists() && knowledge.listFiles() != null) {
            for (File file : Objects.requireNonNullElse(knowledge.listFiles(), new File[0])) {
                boolean b = file.delete();
                if (!b) log.error("Failed to delete file: %s".formatted(file.getAbsolutePath()));
            }
        }
        log.debug("Cleaned Knowledge Folder");
        try {
            FileUtil.extractResource("/org/rawedit/unitseditor/docs/eaw-lua-doc.xml", builtinKnowledge);
            FileUtil.extractResource("/org/rawedit/unitseditor/docs/eaw-xml-doc.xml", builtinKnowledge);
            FileUtil.extractResource("/org/rawedit/unitseditor/docs/eaw-xml-experimental.xml", builtinKnowledge);
            FileUtil.extractResource("/org/rawedit/unitseditor/docs/examples.md", builtinKnowledge);
            // TODO: Add more references
        } catch (IOException e) {
            log.error("Failed to extract knowledge base to " + Instance.knowledge);
            log.error(e);
        }
        // Install file watcher if opening a project
        if ((lastProject != null && !lastProject.isEmpty()) || (openPath != null && !openPath.isEmpty())) {
            File projectDir = new File(openPath != null ? openPath : lastProject);
            if (projectDir.exists() && projectDir.isDirectory()) {
                File dataDar = FileUtil.findSubFile(projectDir, "Data");
                try {
                    Instance.fileWatcher = new FileWatcher(dataDar.toPath(), true);
                    Instance.initFileWatcher();
                } catch (IOException e) {
                    log.error("Failed to initialize file watcher for project: " + lastProject);
                    log.error(e);
                }
            }
        }
    }

    private void openNextWindow() {
        hideWindow();
        // If demo mode, launch demo window
        if (demo) {
            new WindowBuilder()
                    .setLayoutFile(DemoWindow.LAYOUT)
                    .setTitle(DemoWindow.TITLE)
                    .setMinHeight(720).setMinWidth(1280)
                    .create();
        }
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
        } else if (lastProject == null && openPath == null) {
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
                    .setCustomTitleBar(true)
                    .setArgs(Project.fromPath(openPath != null ? openPath : lastProject))
                    .create();
        }
    }

    @Override
    public void putArguments(Queue<Object> args) {
        super.putArguments(args);
        if (!args.isEmpty()) {
            Object list = args.poll();
            List<String> argList = ArrayUtil.castListTo(list, String.class);
            demo = argList.contains(KEY_DEMO);
            int openIndex = argList.indexOf(KEY_OPEN_PROJECT);
            if (openIndex > -1) {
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
