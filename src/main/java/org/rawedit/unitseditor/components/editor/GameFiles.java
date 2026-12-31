package org.rawedit.unitseditor.components.editor;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Files that an editor shows but must not write: those of the game, of a mod this one builds on, and entries of
 * archives. Saving such a file puts it into the mod, where the game prefers it to the original.
 */
public final class GameFiles {

    private static final Logger log = Logger.getClientInstance();
    private static final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
            Language.getLocale(), GameFiles.class.getClassLoader());

    private GameFiles() {
    }

    public static boolean isReadOnly(File file) {
        return file != null && locationOf(file) != null;
    }

    /**
     * Where a file that must not be written comes from, or null for all others.
     */
    public static ResourceLocation locationOf(File file) {
        ResourceLocation location = ResourceCache.locationOf(file);
        if (location != null && !location.isLoose()) return location;
        ResourceIndex resources = Instance.getResources();
        Project project = Instance.project;
        if (resources == null || project == null) return null;
        Path path = file.toPath().toAbsolutePath().normalize();
        if (path.startsWith(project.data().toPath().toAbsolutePath().normalize())) return null;
        for (DataTier tier : resources.tiers()) {
            Path data = tier.data().toPath().toAbsolutePath().normalize();
            if (tier.editable() || !path.startsWith(data)) continue;
            return new ResourceLocation("Data/" + data.relativize(path).toString().replace('\\', '/'), tier, file, null,
                    null);
        }
        return null;
    }

    /** The place of a file in the mod, whether it exists there or not. */
    private static File target(ResourceLocation location) throws IOException {
        File data = Instance.project.data();
        if (!location.path().toLowerCase(Locale.ROOT).startsWith("data/")) throw new IOException(location.path());
        File target = FileUtil.findSubFile(data, location.path().substring("Data/".length()).split("/"));
        if (!target.toPath().normalize().startsWith(data.toPath().normalize())) throw new IOException(location.path());
        return target;
    }

    /**
     * Puts a file into the mod. One that is there already is not touched.
     *
     * @return the file in the mod, or null if that failed, which the user was told
     */
    public static File copyToMod(ResourceLocation location) {
        try {
            File target = target(location);
            if (!target.exists()) {
                ResourceCache.copyToProject(location, Instance.project.data());
                Instance.updateIndexingData(List.of(target));
            }
            return target;
        } catch (IOException e) {
            showError(e);
            return null;
        }
    }

    /**
     * Saves an editor with a file it must not write into the mod. Afterwards the editor shows the new file.
     *
     * @return false if the editor may write its file itself
     */
    public static boolean save(Editor editor) {
        ResourceLocation location = editor.getCurrentFile() == null ? null : locationOf(editor.getCurrentFile());
        if (location == null) return false;
        try {
            File target = target(location);
            if (target.exists() && !confirmReplace(target)) return true;
            Files.createDirectories(target.getParentFile().toPath());
            editor.saveAs(target);
            if (!target.equals(editor.getCurrentFile())) return true;
            Instance.updateIndexingData(List.of(target));
            for (Node node = editor.getNode(); node != null; node = node.getParent()) {
                if (node instanceof EditorArea area) area.fileChanged(editor);
            }
        } catch (IOException e) {
            showError(e);
        }
        return true;
    }

    private static boolean confirmReplace(File target) {
        return new DialogBuilder().setAlertType(Alert.AlertType.CONFIRMATION)
                .setTitle(texts.getString("game_file.replace.title"))
                .setHeaderText(texts.getString("game_file.replace.header").formatted(target.getName()))
                .setContentText(texts.getString("game_file.replace.content"))
                .build().showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private static void showError(IOException e) {
        log.error(e);
        new DialogBuilder().setAlertType(Alert.AlertType.ERROR).setTitle(texts.getString("game_file.failed"))
                .setHeaderText(texts.getString("game_file.failed")).setContentText(String.valueOf(e.getMessage()))
                .build().show();
    }
}
