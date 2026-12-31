package org.rawedit.unitseditor.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.launcher.RunConfiguration.Start;
import org.rawedit.unitseditor.launcher.RunConfiguration.Target;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The run configurations of a mod, kept in {@code <mod>/.ue/run_configurations.json}.
 */
public final class RunConfigurations {

    private static final Logger log = Logger.getClientInstance();

    private final File file;
    private final List<RunConfiguration> all = new ArrayList<>();
    private String selected = "";

    private RunConfigurations(File file) {
        this.file = file;
    }

    /**
     * Reads the configurations of a project. A project without any gets one for every way to play found on this computer.
     */
    public static RunConfigurations of(Project project) {
        RunConfigurations result = new RunConfigurations(new File(project.path(), ".ue/run_configurations.json"));
        if (result.file.isFile()) {
            try {
                JSONObject json = new JSONObject(Files.readString(result.file.toPath()));
                for (Object entry : json.getJSONArray("configurations")) {
                    result.all.add(RunConfiguration.fromJson((JSONObject) entry));
                }
                result.selected = json.optString("selected");
            } catch (IOException | JSONException | ClassCastException e) {
                log.warning("Cannot read " + result.file + ": " + e.getMessage());
            }
        }
        if (result.all.isEmpty()) result.all.addAll(defaults(project.gameType()));
        return result;
    }

    /**
     * One configuration per program that is installed, the original game first.
     */
    public static List<RunConfiguration> defaults(GameType game) {
        List<RunConfiguration> result = new ArrayList<>();
        GameLocator.Installation installation = GameLocator.findInstallation();
        if (installation != null) {
            boolean steam = isSteam(installation);
            result.add(RunConfiguration.of(steam ? "Steam" : "Empire at War",
                    steam ? Target.STEAM : Target.STANDALONE, game, Start.MENU));
        }
        if (EawAdvanced.find() != null || result.isEmpty()) {
            result.add(RunConfiguration.of("EAW Advanced", Target.EAW_ADVANCED, game, Start.MENU));
            result.add(RunConfiguration.of("EAW Advanced: Sandbox", Target.EAW_ADVANCED, game, Start.SANDBOX));
            result.add(RunConfiguration.of("EAW Advanced: Check", Target.EAW_ADVANCED, game, Start.CHECK));
        }
        return result;
    }

    public static boolean isSteam(GameLocator.Installation installation) {
        String path = installation.root().getPath().replace('\\', '/').toLowerCase(java.util.Locale.ROOT);
        return path.contains("/steamapps/");
    }

    public List<RunConfiguration> all() {
        return List.copyOf(all);
    }

    /** The configuration the play button starts. */
    public RunConfiguration selected() {
        RunConfiguration found = find(selected);
        return found != null ? found : all.getFirst();
    }

    /** A configuration by its name, or {@code null}. */
    public RunConfiguration find(String name) {
        return all.stream().filter(c -> c.name().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    public void select(String name) {
        selected = name;
        save();
    }

    public void replace(List<RunConfiguration> configurations) {
        all.clear();
        all.addAll(configurations);
        save();
    }

    private void save() {
        JSONArray list = new JSONArray();
        all.forEach(c -> list.put(c.toJson()));
        try {
            Files.createDirectories(file.getParentFile().toPath());
            Files.writeString(file.toPath(),
                    new JSONObject().put("selected", selected).put("configurations", list).toString(2));
        } catch (IOException e) {
            log.error("Cannot write " + file + ": " + e.getMessage());
        }
    }
}
