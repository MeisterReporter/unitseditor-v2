package org.rawedit.unitseditor.vfs;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the installed game, the Steam libraries and the mods, and puts together the tiers of a project.
 */
public final class GameLocator {

    /** Steam's id of Empire at War, also the folder of its Workshop items. */
    public static final String STEAM_APP_ID = "32470";

    private static final Logger log = Logger.getClientInstance();
    private static final String STEAM_GAME = "Star Wars Empire at War";
    private static final Pattern VDF_PATH = Pattern.compile("\"path\"\\s+\"([^\"]+)\"");

    /**
     * An installation of the game.
     *
     * @param root    the folder that holds {@code GameData} and {@code corruption}
     * @param eawData the {@code Data} folder of the base game
     * @param focData the {@code Data} folder of Forces of Corruption, or {@code null}
     */
    public record Installation(File root, File eawData, File focData) {
    }

    /**
     * A mod found on this computer.
     *
     * @param workshopId the Steam Workshop id, or {@code null} for a mod in a Mods folder
     */
    public record InstalledMod(String name, File folder, String workshopId) {
        @Override
        public String toString() {
            return name;
        }
    }

    private GameLocator() {
    }

    // ---------------
    // Installation --
    // ---------------

    /**
     * The installation from the settings, or else the first one found in the usual places.
     *
     * @return the installation or {@code null}
     */
    public static Installation findInstallation() {
        for (File candidate : candidates()) {
            Installation found = installationAt(candidate);
            if (found != null) return found;
        }
        return null;
    }

    private static List<File> candidates() {
        List<File> result = new ArrayList<>();
        String configured = SettingsManager.getInstance().getGlobal().getString(ProgramSettings.KEY_EXECUTABLE_PATH);
        if (configured != null && !configured.isBlank()) result.add(new File(configured));
        for (File library : steamLibraries()) {
            result.add(sub(library, "steamapps", "common", STEAM_GAME));
        }
        String home = System.getProperty("user.home");
        if (isWindows()) {
            for (String root : List.of("C:\\GOG Games", "C:\\Program Files (x86)\\GOG Galaxy\\Games",
                    "C:\\Program Files (x86)\\GOG.com", "C:\\Program Files (x86)\\LucasArts")) {
                result.add(new File(root, "Star Wars - Empire At War Gold"));
                result.add(new File(root, STEAM_GAME));
            }
        } else {
            result.add(new File(home, "Games/star-wars-empire-at-war-gold-pack"));
            result.add(new File(home, "GOG Games/Star Wars - Empire At War Gold"));
        }
        return result;
    }

    /**
     * Reads an installation from any path of it: its root, an edition's folder, a Data folder or an executable.
     *
     * @return the installation, or {@code null} if there is none
     */
    public static Installation installationAt(File place) {
        if (place == null) return null;
        File folder = place.isDirectory() ? place : place.getParentFile();
        for (int up = 0; up <= 2 && folder != null; up++, folder = folder.getParentFile()) {
            File eaw = sub(folder, "GameData", "Data");
            if (!eaw.isDirectory()) continue;
            File foc = sub(folder, "corruption", "Data");
            // GOG installs the expansion as EAWX
            if (!foc.isDirectory()) foc = sub(folder, "EAWX", "Data");
            return new Installation(folder, eaw, foc.isDirectory() ? foc : null);
        }
        return null;
    }

    // --------
    // Steam --
    // --------

    /**
     * The folders in which Steam keeps games, the installation itself and every library added to it.
     */
    public static List<File> steamLibraries() {
        Set<File> result = new LinkedHashSet<>();
        for (File steam : steamFolders()) {
            if (!steam.isDirectory()) continue;
            result.add(real(steam));
            File list = sub(steam, "steamapps", "libraryfolders.vdf");
            if (!list.isFile()) continue;
            try {
                Matcher matcher = VDF_PATH.matcher(Files.readString(list.toPath()));
                while (matcher.find()) {
                    File library = new File(matcher.group(1).replace("\\\\", "\\"));
                    if (library.isDirectory()) result.add(real(library));
                }
            } catch (IOException e) {
                log.warning("Cannot read " + list + ": " + e.getMessage());
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * Where Steam itself may be installed, existing or not.
     */
    public static List<File> steamFolders() {
        String home = System.getProperty("user.home");
        if (isWindows()) {
            return List.of(new File("C:\\Program Files (x86)\\Steam"), new File("C:\\Program Files\\Steam"));
        }
        return List.of(
                new File(home, ".steam/steam"),
                new File(home, ".local/share/Steam"),
                // Flatpak, in its current and its older layout
                new File(home, ".var/app/com.valvesoftware.Steam/.local/share/Steam"),
                new File(home, ".var/app/com.valvesoftware.Steam/data/Steam"),
                new File(home, "snap/steam/common/.local/share/Steam")
        );
    }

    // -------
    // Mods --
    // -------

    /**
     * Every mod in the Mods folders of the game and in the Steam Workshop, sorted by name.
     */
    public static List<InstalledMod> findMods() {
        List<InstalledMod> result = new ArrayList<>();
        Installation game = findInstallation();
        if (game != null) {
            addMods(result, sub(game.eawData().getParentFile(), "Mods"), false);
            if (game.focData() != null) addMods(result, sub(game.focData().getParentFile(), "Mods"), false);
        }
        for (File library : steamLibraries()) {
            addMods(result, sub(library, "steamapps", "workshop", "content", STEAM_APP_ID), true);
        }
        result.sort(Comparator.comparing(m -> m.name().toLowerCase(Locale.ROOT)));
        return result;
    }

    private static void addMods(List<InstalledMod> result, File folder, boolean workshop) {
        File[] mods = folder.listFiles(File::isDirectory);
        if (mods == null) return;
        for (File mod : mods) {
            if (!sub(mod, "Data").isDirectory()) continue;
            result.add(new InstalledMod(modName(mod, workshop), mod, workshop ? mod.getName() : null));
        }
    }

    /**
     * The name a mod gives itself in its {@code modinfo.json}, or its folder's name.
     */
    public static String modName(File mod, boolean workshop) {
        File info = sub(mod, "modinfo.json");
        if (info.isFile()) {
            try {
                String name = new org.json.JSONObject(Files.readString(info.toPath())).optString("name");
                if (!name.isBlank()) return name;
            } catch (Exception e) {
                log.debug("Cannot read " + info + ": " + e.getMessage());
            }
        }
        return workshop ? "Workshop " + mod.getName() : mod.getName();
    }

    // --------
    // Tiers --
    // --------

    /**
     * The tiers the game would load for a project, in ascending priority: Empire at War, Forces of Corruption for its
     * mods, the base mods from the project's settings, and the project itself.
     */
    public static List<DataTier> tiersOf(Project project) {
        List<DataTier> tiers = new ArrayList<>();
        Installation game = findInstallation();
        File own = real(project.data());
        if (game != null) {
            // Someone may open the game's own data as a project
            if (!real(game.eawData()).equals(own)) {
                tiers.add(new DataTier("Empire at War", DataTier.Kind.EAW, game.eawData()));
            }
            if (project.gameType() == GameType.FoC && game.focData() != null && !real(game.focData()).equals(own)) {
                tiers.add(new DataTier("Forces of Corruption", DataTier.Kind.FOC, game.focData()));
            }
        }
        List<String> mods = SettingsManager.getInstance().getProject(ProjectSettings.class)
                .getList(ProjectSettings.KEY_BASE_MODS, String.class);
        if (mods != null) {
            for (String mod : mods) {
                File folder = new File(mod);
                File data = folder.getName().equalsIgnoreCase("Data") ? folder : sub(folder, "Data");
                if (real(data).equals(own)) continue;
                tiers.add(new DataTier(modName(data.getParentFile(), false), DataTier.Kind.BASE_MOD, data));
            }
        }
        tiers.add(new DataTier(project.name(), DataTier.Kind.PROJECT, project.data()));
        return tiers;
    }

    /** Whether the tiers contain all of the game the project builds upon. */
    public static boolean hasGame(Project project, List<DataTier> tiers) {
        List<DataTier.Kind> needed = project.gameType() == GameType.FoC
                ? List.of(DataTier.Kind.EAW, DataTier.Kind.FOC) : List.of(DataTier.Kind.EAW);
        return tiers.stream().map(DataTier::kind).toList().containsAll(needed);
    }

    // ---------
    // Helper --
    // ---------

    private static File sub(File folder, String... path) {
        return FileUtil.findSubFile(folder, path);
    }

    private static File real(File file) {
        try {
            Path path = file.toPath();
            return Files.exists(path) ? path.toRealPath().toFile() : file.getAbsoluteFile();
        } catch (IOException e) {
            return file.getAbsoluteFile();
        }
    }

    public static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
