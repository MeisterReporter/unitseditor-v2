package org.rawedit.unitseditor.launcher;

import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.unitseditor.data.GameType;

import java.util.ArrayList;
import java.util.List;

/**
 * How the mod is started. The fields below {@link #start} only matter for EAW Advanced; the original game takes nothing
 * but the mod.
 *
 * @param name      shown in the title bar, also how agents choose it
 * @param target    the program
 * @param game      the edition to start
 * @param baseMods  whether the mods this one builds on, from the project's settings, are loaded as well
 * @param saveFirst whether changed files are saved before the start
 * @param start     what EAW Advanced shows first
 * @param map       the map of a battle or of the sandbox, empty for the default one
 * @param players   the players of a battle, as {@code Faction:Team[:bot[:Difficulty]]}
 * @param unit      the unit of the sandbox, empty for the default one
 * @param spawns    units the player begins a battle with, as {@code Type:Count}
 * @param skipIntro whether the intro films are left out
 * @param fog       whether there is fog of war
 * @param window    the size of the window as {@code width x height}, empty for the game's own setting
 * @param arguments further arguments, separated by spaces, quotes keep a value together
 */
public record RunConfiguration(String name, Target target, GameType game, boolean baseMods, boolean saveFirst,
                               Start start, String map, List<String> players, String unit, List<String> spawns,
                               boolean skipIntro, boolean fog, String window, String arguments) {

    public enum Target {STEAM, STANDALONE, EAW_ADVANCED}

    public enum Start {MENU, BATTLE, SANDBOX, CHECK}

    public RunConfiguration {
        players = List.copyOf(players);
        spawns = List.copyOf(spawns);
    }

    /** A configuration with everything at its default. */
    public static RunConfiguration of(String name, Target target, GameType game, Start start) {
        return new RunConfiguration(name, target, game, true, true, start, "",
                start == Start.BATTLE ? List.of("Rebel:0", "Empire:1:bot:Normal") : List.of(),
                "", List.of(), true, true, "", "");
    }

    public RunConfiguration named(String name) {
        return new RunConfiguration(name, target, game, baseMods, saveFirst, start, map, players, unit, spawns,
                skipIntro, fog, window, arguments);
    }

    public JSONObject toJson() {
        return new JSONObject()
                .put("name", name)
                .put("target", target.name())
                .put("game", game.name())
                .put("baseMods", baseMods)
                .put("saveFirst", saveFirst)
                .put("start", start.name())
                .put("map", map)
                .put("players", new JSONArray(players))
                .put("unit", unit)
                .put("spawns", new JSONArray(spawns))
                .put("skipIntro", skipIntro)
                .put("fog", fog)
                .put("window", window)
                .put("arguments", arguments);
    }

    /** Reads a configuration; anything missing or unknown gets its default. */
    public static RunConfiguration fromJson(JSONObject json) {
        return new RunConfiguration(
                json.optString("name", "Run"),
                json.optEnum(Target.class, "target", Target.EAW_ADVANCED),
                json.optEnum(GameType.class, "game", GameType.FoC),
                json.optBoolean("baseMods", true),
                json.optBoolean("saveFirst", true),
                json.optEnum(Start.class, "start", Start.MENU),
                json.optString("map"),
                strings(json.optJSONArray("players")),
                json.optString("unit"),
                strings(json.optJSONArray("spawns")),
                json.optBoolean("skipIntro", true),
                json.optBoolean("fog", true),
                json.optString("window"),
                json.optString("arguments"));
    }

    private static List<String> strings(JSONArray array) {
        List<String> result = new ArrayList<>();
        if (array != null) for (Object value : array) result.add(String.valueOf(value));
        return result;
    }
}
