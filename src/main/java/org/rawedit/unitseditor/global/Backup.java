package org.rawedit.unitseditor.global;

import org.apache.commons.io.FileUtils;
import org.rawedit.logging.Logger;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;

public class Backup {

    private static final Logger log = Logger.getClientInstance();

    public static void backupFiles(File backup, int maxBackups, File... files) {
        if (backup == null) {
            log.debug("The Backup File is null");
            return;
        }
        if (maxBackups <= 0) {
            log.debug("The maximum Backups have been set lower than zero, so no backups will be created");
            return;
        }
        // Create Backup Folder
        if (!backup.exists()) {
            try {
                if (backup.mkdirs()) {
                    log.success("Created MTD Backup Directory");
                } else {
                    log.error("Failed to Create MTD Directory");
                }
            } catch (Exception e) {
                log.error(e);
            }
        }
        if (backup.exists()) {
            File[] backupFolders = backup.listFiles(File::isDirectory);
            int backupFolderCount = backupFolders.length;

            // Create new Dir
            Date now = new Date();
            String time = TimeUtils.dateToString(now);
            File currentBackup = new File(backup.getAbsolutePath(), time);
            currentBackup.mkdir();
            log.debug("Created Backup Directory: " + time);

            // Remove Old Directory
            if (backupFolderCount >= maxBackups) {
                Arrays.sort(backupFolders, Comparator.comparingLong(File::lastModified));
                int foldersToDelete = (backupFolderCount + 1) - maxBackups;
                log.debug("Folders to delete: " + foldersToDelete);
                for (int i = 0; i < foldersToDelete; i++) {
                    File oldestDir = backupFolders[i];
                    try {
                        FileUtils.deleteDirectory(oldestDir);
                        log.debug("Removed old Directory: " + oldestDir.getName());
                    } catch (IOException e) {
                        log.error(e);
                    }
                }
            }

            // Copy Files
            try {
                for (File f : files) {
                    FileUtils.copyFile(f, new File(currentBackup.getAbsolutePath(), f.getName()));
                }

                log.debug("Copied Files to backup folder");
            } catch (Exception e) {
                log.error(e);
            }
        }
    }
}
