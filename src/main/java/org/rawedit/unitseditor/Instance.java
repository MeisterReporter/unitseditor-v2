package org.rawedit.unitseditor;

import javafx.application.Platform;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.global.GameConstants;
import org.rawedit.unitseditor.global.GameObjectFiles;
import org.rawedit.unitseditor.hardpoints.HardpointData;
import org.rawedit.unitseditor.hardpoints.projectiles.ProjectileData;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;

public class Instance {

    private static final String HARDPOINTS_ID = "HARDPOINTS";
    private static final String GAME_CONSTANTS_ID = "GAME_CONSTANTS";
    private static final String PROJECTILES_ID = "PROJECTILES";
    private static final String GAME_OBJECTS_ID = "GAME_OBJECTS";
    private static final String LOCALIZATION_ID = "LOCALIZATION";
    private static final String MEGA_TEXTURE_ID = "MEGA_TEXTURE";

    public static Project project;

    private static HardpointData hardpointData;
    private static GameConstants gameConstants;
    private static ProjectileData projectileData;
    private static GameObjectFiles gameObjectFiles;
    private static DATLanguageCollection datLanguageCollection;
    private static MegaTextureDirectory megaTextureDirectory;

    public static void loadResources() {
        if (project == null || project.path().isEmpty()) {
            throw new IllegalStateException("No project loaded.");
        }
        loadHardpointData();
        loadGameConstants();
        loadProjectileData();
        loadGameObjectFiles();
        loadLocalizationFiles();
        loadMegaTextureData();
    }

    // ---------
    // Getter --
    // ---------

    public static HardpointData getHardpointData() {
        return hardpointData;
    }

    public static GameConstants getGameConstants() {
        return gameConstants;
    }

    public static ProjectileData getProjectileData() {
        return projectileData;
    }

    public static GameObjectFiles getGameObjectFiles() {
        return gameObjectFiles;
    }

    public static DATLanguageCollection getLanguageCollection() {
        return datLanguageCollection;
    }

    public static MegaTextureDirectory getMegaTextureDirectory() {
        return megaTextureDirectory;
    }


    // -------------------------
    // Private Helper Methods --
    // -------------------------

    private static void loadHardpointData() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(HARDPOINTS_ID, "Loading Hardpoint Data...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            hardpointData = new HardpointData(project.workspace());
            hardpointData.getData();
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(HARDPOINTS_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadGameConstants() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(GAME_CONSTANTS_ID, "Loading Game Constants...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            gameConstants = new GameConstants(project.workspace());
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(GAME_CONSTANTS_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadProjectileData() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(PROJECTILES_ID, "Loading Projectiles...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            projectileData = new ProjectileData(project.workspace());
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(PROJECTILES_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadGameObjectFiles() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(GAME_OBJECTS_ID, "Loading GameObject Files...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            gameObjectFiles = new GameObjectFiles(project.workspace());
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(GAME_OBJECTS_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadLocalizationFiles() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(LOCALIZATION_ID, "Loading DAT...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            datLanguageCollection = new DATLanguageCollection(project.workspace());
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(LOCALIZATION_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }

    private static void loadMegaTextureData() {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(MEGA_TEXTURE_ID, "Loading MTD...");
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            megaTextureDirectory = new MegaTextureDirectory(project.workspace());
            Platform.runLater(() -> {
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(MEGA_TEXTURE_ID);
            });
        });
        loadThread.setDaemon(true);
        loadThread.start();
    }
}
