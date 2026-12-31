package org.rawedit.unitseditor.components.editors.alamo;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * File access of the Alamo editors.
 */
public final class AlamoFiles {

    private static ResourceProvider provider;

    private AlamoFiles() {
    }

    /**
     * Sets where models and animations are looked up that do not lie next to the opened file. Without one it is only the
     * folder of the project.
     */
    public static void setResourceProvider(ResourceProvider provider) {
        AlamoFiles.provider = provider;
    }

    public static ResourceProvider getResourceProvider() {
        if (provider != null) return provider;
        // A new one every time, so that it knows files that were added in the meantime
        return new FolderResources(Instance.project != null ? new File(Instance.project.path()) : null);
    }

    /**
     * Writes a file. The old one is only replaced once the new one is complete.
     *
     * @param backup whether to keep a copy of the old file in the backup folder
     */
    public static void write(File file, byte[] bytes, boolean backup) throws IOException {
        if (backup && file.exists() && Instance.project != null) {
            Backup.backupFiles(
                    new File(System.getProperty("user.home"), "/.ue/Backup/ALO/" + file.getName()),
                    SettingsManager
                            .getInstance()
                            .getProject(ProjectSettings.class)
                            .getInt(ProjectSettings.KEY_DAT_BACKUPS),
                    file
            );
        }
        Path target = file.toPath().toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), "." + file.getName(), ".tmp");
        try {
            Files.write(temporary, bytes);
            copyPermissions(target, temporary);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * Temporary files can only be read by their owner, which is not what the user expects of a mod.
     */
    private static void copyPermissions(Path from, Path to) throws IOException {
        try {
            Files.setPosixFilePermissions(to, Files.exists(from) ? Files.getPosixFilePermissions(from)
                    : PosixFilePermissions.fromString("rw-r--r--"));
        } catch (UnsupportedOperationException e) {
            // Windows, where a new file inherits the permissions of its folder
        }
    }

    /**
     * Finds resources in a folder, whatever the case of their names is.
     */
    private static final class FolderResources implements ResourceProvider {

        private final File root;
        private final Map<File, Map<String, File>> folders = new HashMap<>();

        private FolderResources(File root) {
            this.root = root;
        }

        private File find(String path) {
            File current = root;
            for (String segment : path.split("[/\\\\]")) {
                if (current == null) return null;
                current = folders.computeIfAbsent(current, FolderResources::list)
                        .get(segment.toLowerCase(Locale.ROOT));
            }
            return current;
        }

        private static Map<String, File> list(File folder) {
            Map<String, File> result = new HashMap<>();
            File[] files = folder.listFiles();
            if (files != null) {
                for (File file : files) result.put(file.getName().toLowerCase(Locale.ROOT), file);
            }
            return result;
        }

        @Override
        public byte[] read(String path) {
            File file = find(path);
            try {
                return file != null && file.isFile() ? Files.readAllBytes(file.toPath()) : null;
            } catch (IOException e) {
                return null;
            }
        }

        @Override
        public boolean exists(String path) {
            File file = find(path);
            return file != null && file.isFile();
        }
    }
}
