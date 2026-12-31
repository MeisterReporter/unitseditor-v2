package org.rawedit.unitseditor.data;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

public record Project(String path, String name, GameType gameType) {

    /**
     * Get the Data folder of the project, creating it if it doesn't exist.
     *
     * @return The Data folder with all relevant mod files.
     */
    public File data() {
        File data = FileUtil.findSubFile(new File(path), "Data");
        if (!data.exists()) data.mkdirs();
        return data;
    }

    /**
     * Get the absolute path to the workspace (Data folder) of the project.
     *
     * @return The absolute path to the Data folder.
     */
    public String workspace() {
        return data().getAbsolutePath();
    }

    /**
     * The path the game knows the mod by: relative to the game if the mod lies in its Mods folder, else the full path.
     */
    public String modPath() {
        File folder = new File(path).getAbsoluteFile();
        File parent = folder.getParentFile();
        if (parent != null && parent.getName().equalsIgnoreCase("Mods")) {
            return parent.getName() + "/" + folder.getName();
        }
        return path;
    }

    public static Project fromPath(String path) {
        String name = new File(path).getName();
        // The game type is marked by an empty file in the settings folder
        File configFolder = new File(path, ".ue");
        boolean isEaW = new File(configFolder, ".eaw").exists();
        boolean isFoC = new File(configFolder, ".foc").exists();
        GameType gameType = isFoC ? GameType.FoC : GameType.EaW;
        if (isEaW == isFoC) {
            // Almost all mods are for the expansion, those for the base game lie in its folder
            gameType = path.toLowerCase(Locale.ROOT).contains("gamedata") ? GameType.EaW : GameType.FoC;
            mark(path, gameType);
        }
        return new Project(path, name, gameType);
    }

    /** Remembers which edition of the game a mod is for. */
    public static void mark(String path, GameType type) {
        File configFolder = new File(path, ".ue");
        try {
            Files.createDirectories(configFolder.toPath());
            File marker = new File(configFolder, type == GameType.FoC ? ".foc" : ".eaw");
            File other = new File(configFolder, type == GameType.FoC ? ".eaw" : ".foc");
            Files.deleteIfExists(other.toPath());
            if (!marker.exists()) Files.createFile(marker.toPath());
        } catch (IOException e) {
            // A mod in a read-only folder can still be viewed
            Logger.getClientInstance().warning("Cannot write to " + configFolder + ": " + e.getMessage());
        }
    }
}
