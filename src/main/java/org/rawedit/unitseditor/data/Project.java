package org.rawedit.unitseditor.data;

import java.io.File;
import java.io.IOException;
import java.util.regex.Pattern;

public record Project(String path, String name, GameType gameType) {

    /**
     * Get the Data folder of the project, creating it if it doesn't exist.
     *
     * @return The Data folder with all relevant mod files.
     */
    public File data() {
        File data = new File(path, "Data");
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

    public String modPath() {
        String path = path();
        if (path.toLowerCase().contains("mods")) {
            String[] parts = path.split("(Mods|mods)");
            if (parts.length > 1) {
                String firstPart = null;
                if (path.contains("Mods")) firstPart = "Mods";
                if (path.contains("mods")) firstPart = "mods";
                if (firstPart != null) return firstPart + parts[1];
            }
        }
        return path;
    }

    public static Project fromPath(String path) {
        String[] parts = path.split(Pattern.quote(File.separator));
        String name = parts[parts.length - 1];
        // Determine game type
        File configFolder = new File(path, ".ue");
        File eaw = new File(configFolder, ".eaw");
        File foc = new File(configFolder, ".foc");
        GameType gameType = GameType.EaW;
        boolean unknown = false;
        if (configFolder.exists()) {
            boolean isEaW = eaw.exists();
            boolean isFoC = foc.exists();
            gameType = isFoC ? GameType.FoC : GameType.EaW;
            if ((isEaW && isFoC) || (!isEaW && !isFoC)) {
                unknown = true;
            }
        } else {
            unknown = true;
        }
        // If unknown, create config folder and default to EaW
        if (unknown) {
            configFolder.mkdirs();
            if (eaw.exists()) eaw.delete();
            if (foc.exists()) foc.delete();
            try {
                new File(configFolder, ".eaw").createNewFile();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        return new Project(path, name, gameType);
    }
}
