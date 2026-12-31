package org.rawedit.unitseditor.global;

import org.apache.commons.io.FileUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;

public class Backup {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Copies files into a new, dated folder, and removes the oldest folders above the limit.
     * <p>
     * Every project has folders of its own, so opening one mod never pushes out the backups of another. Nothing is
     * copied if the newest backup already holds the same content.
     *
     * @param backup     the folder for backups of this kind of file
     * @param maxBackups how many backups to keep per project, none if it is not positive
     * @param files      the files to save; those that do not exist are left out
     */
    public static synchronized void backupFiles(File backup, int maxBackups, File... files) {
        if (backup == null || maxBackups <= 0 || files == null) return;
        List<File> existing = Arrays.stream(files).filter(File::isFile).toList();
        if (existing.isEmpty()) return;

        File folder = Instance.project == null ? backup : new File(backup, "%s-%08x".formatted(
                Instance.project.name().replaceAll("[^\\w-]", "_"), Instance.project.workspace().hashCode()));
        if (!folder.isDirectory() && !folder.mkdirs()) {
            log.error("Failed to create the backup folder " + folder);
            return;
        }
        List<File> old = new ArrayList<>(Arrays.asList(Objects.requireNonNullElse(
                folder.listFiles(File::isDirectory), new File[0])));
        old.sort(Comparator.comparingLong(File::lastModified));
        try {
            if (!old.isEmpty() && holds(old.getLast(), existing)) return;
            File current = new File(folder, TimeUtils.dateToString(new Date()));
            for (File file : existing) FileUtils.copyFileToDirectory(file, current);
            log.debug("Created backup " + current);
            // Only make room after the new backup is complete
            for (int i = 0; i < old.size() + 1 - maxBackups; i++) FileUtils.deleteDirectory(old.get(i));
        } catch (IOException e) {
            log.error("Failed to create a backup in " + folder);
            log.error(e);
        }
    }

    private static boolean holds(File backup, List<File> files) throws IOException {
        for (File file : files) {
            File copy = new File(backup, file.getName());
            if (!copy.isFile() || Files.mismatch(file.toPath(), copy.toPath()) >= 0) return false;
        }
        return true;
    }
}
