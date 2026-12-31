package org.rawedit.unitseditor.launcher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.launcher.RunConfiguration.Start;
import org.rawedit.unitseditor.launcher.RunConfiguration.Target;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunConfigurationTest {

    private static final GameLocator.Installation GAME = new GameLocator.Installation(new File("/game"),
            new File("/game/GameData/Data"), new File("/game/corruption/Data"));

    private static List<String> command(RunConfiguration run, String... mods) {
        return EawAdvanced.command(new File("/opt/eaw"), GAME, run, List.of(mods).stream().map(File::new).toList(), false);
    }

    @Test
    void theModIsLoadedAboveTheModsItBuildsOn() {
        List<String> command = command(RunConfiguration.of("x", Target.EAW_ADVANCED, GameType.FoC, Start.MENU),
                "/mods/Base", "/mods/My Mod");
        assertEquals(List.of("/opt/eaw", "--game=foc", "--eaw-data=/game/GameData/Data", "--foc-data=/game/corruption/Data",
                "--mod=/mods/Base", "--mod=/mods/My Mod", "--no-intro"), command);
    }

    @Test
    void theBaseGameDoesNotGetTheAddOn() {
        List<String> command = command(RunConfiguration.of("x", Target.EAW_ADVANCED, GameType.EaW, Start.CHECK));
        assertEquals(List.of("/opt/eaw", "--game=eaw", "--eaw-data=/game/GameData/Data", "--diag-xml"), command);
    }

    @Test
    void aBattleHasPlayersAndUnits() {
        RunConfiguration run = new RunConfiguration("x", Target.EAW_ADVANCED, GameType.FoC, true, true, Start.BATTLE,
                "_MP_Space_Kuat", List.of("Rebel:0", "Empire:1:bot:Hard"), "ignored", List.of("X-Wing:4"), true, false,
                "1280 x 720", "--language=german --movie=\"a b\"");
        List<String> command = command(run);
        assertEquals(List.of("--map=_MP_Space_Kuat", "--player=Rebel:0", "--player=Empire:1:bot:Hard",
                "--spawn=X-Wing:4", "--no-fog", "--window-size=1280x720", "--language=german", "--movie=a b"),
                command.subList(4, command.size()));
    }

    @Test
    void theSandboxShowsItsUnit() {
        RunConfiguration sandbox = RunConfiguration.of("x", Target.EAW_ADVANCED, GameType.FoC, Start.SANDBOX);
        assertEquals("--sandbox", command(sandbox).getLast());
    }

    @Test
    void configurationsSurviveBeingSaved(@TempDir Path folder) {
        Project project = new Project(folder.toString(), "Test", GameType.FoC);
        RunConfigurations configurations = RunConfigurations.of(project);
        RunConfiguration mine = new RunConfiguration("Mine", Target.STEAM, GameType.EaW, false, false, Start.BATTLE,
                "map", List.of("Rebel:0"), "unit", List.of("A:1"), false, false, "1x1", "--x");
        configurations.replace(List.of(mine, mine.named("Other")));
        configurations.select("Other");

        RunConfigurations read = RunConfigurations.of(project);
        assertEquals(List.of(mine, mine.named("Other")), read.all());
        assertEquals("Other", read.selected().name());
    }

    @Test
    void theOriginalGameGetsShortPaths() {
        Project inMods = new Project("/home/mods/Game/corruption/Mods/RAWEdit", "RAWEdit", GameType.FoC);
        assertEquals("Mods/RAWEdit", inMods.modPath());
        assertEquals("MODPATH=Mods/RAWEdit", SteamGameLauncher.modArgument(new File(inMods.path()), inMods.modPath()));
        assertEquals("STEAMMOD=1125571106", SteamGameLauncher.modArgument(
                new File("/s/steamapps/workshop/content/32470/1125571106"), "/s/steamapps/workshop/content/32470/1125571106"));
        assertTrue(RunConfigurations.isSteam(new GameLocator.Installation(new File("/s/steamapps/common/G"), null, null)));
        assertFalse(RunConfigurations.isSteam(GAME));
    }
}
