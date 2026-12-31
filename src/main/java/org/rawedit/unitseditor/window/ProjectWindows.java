package org.rawedit.unitseditor.window;

import javafx.scene.control.Alert;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

/**
 * Opens projects and the window to choose one, and remembers which were open.
 */
public final class ProjectWindows {

    private static final int MOST_RECENT = 15;

    private ProjectWindows() {
    }

    /** The mods opened before, the last one first, without those that no longer exist. */
    public static List<String> recent() {
        return SettingsManager.getInstance().getGlobal().getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class)
                .stream().filter(path -> new File(path).isDirectory()).toList();
    }

    public static void forget(String path) {
        ProgramSettings settings = SettingsManager.getInstance().getGlobal();
        List<String> paths = new ArrayList<>(settings.getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class));
        paths.remove(path);
        settings.set(ProgramSettings.KEY_RECENT_PROJECTS, paths);
        settings.save();
    }

    public static MainWindow open(String path) {
        Project project = Project.fromPath(path);
        ProgramSettings settings = SettingsManager.getInstance().getGlobal();
        List<String> paths = new ArrayList<>(settings.getList(ProgramSettings.KEY_RECENT_PROJECTS, String.class));
        paths.remove(project.path());
        paths.addFirst(project.path());
        settings.set(ProgramSettings.KEY_RECENT_PROJECTS,
                new ArrayList<>(paths.subList(0, Math.min(paths.size(), MOST_RECENT))));
        settings.set(ProgramSettings.KEY_LAST_OPEN_PROJECT, project.path());
        settings.save();
        return (MainWindow) new WindowBuilder()
                .setLayoutFile(MainWindow.LAYOUT)
                .setTitle(project.name() + " – " + MainWindow.TITLE)
                .setResourceBundle(MainWindow.BUNDLE)
                .setMinHeight(720).setMinWidth(1280)
                .setCustomTitleBar(true)
                .setArgs(project)
                .create();
    }

    public static void showChooser() {
        new WindowBuilder()
                .setLayoutFile(RecentProjectsWindow.LAYOUT)
                .setTitle(MainWindow.TITLE)
                .setResourceBundle(RecentProjectsWindow.BUNDLE)
                .setCustomTitleBar(true)
                .setMinHeight(480).setMinWidth(640)
                .create();
    }

    /**
     * Lets the user choose the folder of a mod.
     *
     * @return the folder that contains Data, or null
     */
    public static String chooseFolder(Stage owner) {
        ResourceBundle bundle = ResourceBundle.getBundle(RecentProjectsWindow.BUNDLE, Language.getLocale(),
                ProjectWindows.class.getClassLoader());
        File start = new File(System.getProperty("user.home"));
        List<String> recent = recent();
        if (!recent.isEmpty() && new File(recent.getFirst()).getParentFile() != null) {
            start = new File(recent.getFirst()).getParentFile();
        }
        while (true) {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(bundle.getString("chooser.open"));
            chooser.setInitialDirectory(start);
            File folder = chooser.showDialog(owner);
            if (folder == null) return null;
            File mod = modFolder(folder);
            if (mod != null) return mod.getAbsolutePath();
            start = folder;
            new DialogBuilder()
                    .setAlertType(Alert.AlertType.ERROR)
                    .setTitle(bundle.getString("chooser.error.title"))
                    .setHeaderText(bundle.getString("chooser.error.header"))
                    .setContentText(bundle.getString("chooser.error.content"))
                    .build()
                    .showAndWait();
        }
    }

    /** The folder itself or, if somebody chose Data, the one above. */
    static File modFolder(File folder) {
        File[] children = folder.listFiles(File::isDirectory);
        if (children != null) {
            for (File child : children) if (child.getName().equalsIgnoreCase("Data")) return folder;
        }
        return folder.getName().equalsIgnoreCase("Data") ? folder.getParentFile() : null;
    }
}
