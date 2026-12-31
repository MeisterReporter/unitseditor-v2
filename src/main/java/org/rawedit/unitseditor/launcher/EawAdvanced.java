package org.rawedit.unitseditor.launcher;

import org.rawedit.unitseditor.launcher.RunConfiguration.Start;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds EAW Advanced and builds its command line.
 */
public final class EawAdvanced {

    /** An argument, whose value may be quoted as a whole or in part. */
    private static final Pattern ARGUMENT = Pattern.compile("(?:[^\\s\"]|\"[^\"]*\")+");

    private EawAdvanced() {
    }

    /**
     * The program from the settings, or else where its installer puts it.
     *
     * @return the program or {@code null}
     */
    public static File find() {
        String configured = SettingsManager.getInstance().getGlobal().getString(ProgramSettings.KEY_EAW_ADVANCED_PATH);
        return configured != null && !configured.isBlank() ? programAt(new File(configured)) : findInstalled();
    }

    /** The program where its installer puts it, or {@code null}. */
    public static File findInstalled() {
        String home = System.getProperty("user.home");
        List<File> candidates = new ArrayList<>(List.of(
                new File(home, ".local/opt/eaw-advanced"),
                new File(home, ".local/bin/eaw-advanced")));
        String programs = System.getenv("LOCALAPPDATA");
        if (programs != null) candidates.add(new File(programs, "Programs/EmpireAtWarAdvanced"));
        for (File candidate : candidates) {
            File program = programAt(candidate);
            if (program != null) return program;
        }
        return null;
    }

    /** The program itself, given it or the folder it lies in; {@code null} if it is not there. */
    public static File programAt(File place) {
        if (place.isFile()) return place;
        for (String name : List.of("eaw", "eaw.exe")) {
            File program = new File(place, name);
            if (program.isFile()) return program;
        }
        return null;
    }

    /**
     * The command line for a configuration.
     *
     * @param mods             the mods from the lowest to the highest priority, the project last
     * @param unlistedArchives whether archives that {@code megafiles.xml} does not name are loaded
     */
    public static List<String> command(File program, GameLocator.Installation game, RunConfiguration run,
                                       List<File> mods, boolean unlistedArchives) {
        List<String> command = new ArrayList<>();
        command.add(program.getPath());
        boolean expansion = run.game() == GameType.FoC && game.focData() != null;
        command.add(expansion ? "--game=foc" : "--game=eaw");
        command.add("--eaw-data=" + game.eawData().getPath());
        if (expansion) command.add("--foc-data=" + game.focData().getPath());
        for (File mod : mods) command.add("--mod=" + mod.getPath());
        if (unlistedArchives) command.add("--patches");
        if (run.start() == Start.CHECK) {
            command.add("--diag-xml");
        } else {
            boolean battle = run.start() == Start.BATTLE;
            if (battle || run.start() == Start.SANDBOX) {
                if (!run.map().isBlank()) command.add("--map=" + run.map().strip());
                else if (battle) command.add("--map=_MP_Space_Alderaan");
                run.players().forEach(p -> command.add("--player=" + p));
            }
            if (battle) run.spawns().forEach(s -> command.add("--spawn=" + s));
            if (run.start() == Start.SANDBOX) {
                command.add(run.unit().isBlank() ? "--sandbox" : "--sandbox=" + run.unit().strip());
            }
            if (run.start() == Start.MENU && run.skipIntro()) command.add("--no-intro");
            if (battle && !run.fog()) command.add("--no-fog");
            Matcher size = Pattern.compile("(\\d+)\\s*[x×*]\\s*(\\d+)").matcher(run.window());
            if (size.matches()) command.add("--window-size=" + size.group(1) + "x" + size.group(2));
        }
        command.addAll(split(run.arguments()));
        return command;
    }

    /** Splits arguments at spaces, except inside quotes. */
    static List<String> split(String arguments) {
        List<String> result = new ArrayList<>();
        Matcher matcher = ARGUMENT.matcher(arguments);
        while (matcher.find()) result.add(matcher.group().replace("\"", ""));
        return result;
    }
}
