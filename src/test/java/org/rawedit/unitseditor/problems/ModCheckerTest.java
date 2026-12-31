package org.rawedit.unitseditor.problems;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rawedit.unitseditor.parser.EaWLuaParser;
import org.rawedit.unitseditor.parser.ParsingException;
import org.rawedit.unitseditor.problems.ModProblem.Category;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceIndex;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks a small mod on top of a small game. */
class ModCheckerTest {

    @TempDir
    Path folder;

    private void write(String path, String text) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    @BeforeEach
    void createMod() throws IOException {
        write("game/Data/XML/GameObjectFiles.xml", "<Files><File>Units.xml</File></Files>");
        write("game/Data/XML/Units.xml", "<Units/>");
        write("game/Data/Art/Textures/original.tga", "");
        write("mod/Data/XML/Units.xml", "<Units><SpaceUnit Name=\"A\"><Icon_Name>used.tga</Icon_Name>"
                + "<Lua_Script>Used</Lua_Script></SpaceUnit></Units>");
        write("mod/Data/XML/Forgotten.xml", "<Units/>");
        write("mod/Data/Art/Textures/used.tga", "");
        write("mod/Data/Art/Textures/used_bc.dds", "");
        write("mod/Data/Art/Textures/unused.tga", "");
        // Replaces a file of the game, which has its reasons
        write("mod/Data/Art/Textures/original.tga", "");
        write("mod/Data/Scripts/GameObject/Used.lua", "local x = 1");
        write("mod/Data/Scripts/GameObject/Broken.lua", "function (");
    }

    private List<ModProblem> check(boolean syntax, boolean unused) {
        ResourceIndex resources = ResourceIndex.build(List.of(
                new DataTier("Game", DataTier.Kind.EAW, folder.resolve("game/Data").toFile()),
                new DataTier("Mod", DataTier.Kind.PROJECT, folder.resolve("mod/Data").toFile())), false);
        return new ModChecker(text -> List.of(), text -> List.of()).check(resources, syntax, true, unused,
                (done, all) -> {
                }, () -> false);
    }

    private static String names(List<ModProblem> problems, Category category) {
        return problems.stream().filter(p -> p.category() == category).map(p -> p.file().getName()).sorted()
                .collect(Collectors.joining(" "));
    }

    @Test
    void findsFilesNothingUses() {
        List<ModProblem> problems = check(true, true);
        assertEquals("unused.tga", names(problems, Category.UNUSED));
        assertEquals("Broken.lua Forgotten.xml", names(problems, Category.NOT_LOADED));
        assertTrue(problems.stream().filter(p -> p.category() == Category.UNUSED).allMatch(p -> p.line() == 0));
    }

    /** Files that are used although no text holds their whole name. */
    @Test
    void doesNotReportWhatCouldBeUsed() throws IOException {
        write("mod/Data/XML/Units.xml", """
                <Units><SpaceUnit Name="A"><Space_Model_Name>Data\\Art\\Models\\Ship.ALO</Space_Model_Name>
                <Land_Model_Anim_Override_Name>Walker_Other.alo</Land_Model_Anim_Override_Name>
                <Samples>We'll_go.wav Data/Audio/One (2).wav, three &amp; four.wav mistyped.wavv</Samples>
                <Icon>pointer_00.tga</Icon><Alternate_Icon_Prefix>r_</Alternate_Icon_Prefix><I>i_button.tga</I>
                <!-- commented.tga --></SpaceUnit></Units>""");
        write("mod/Data/Scripts/Story/Dialog_One.txt", "DIALOG Spoken_ENG");
        write("mod/Data/Scripts/GameObject/Used.lua", """
                -- in_comment.tga
                --[[ in_block.tga ]] --[==[ in_block2.tga ]==]
                Play("movie_" .. number)
                Play(string.format("scene_%02d", 3))
                Play(name .. "_night")
                Play("a--b.tga", 'after.tga')
                base = "city"
                """);
        String particle = "\u0005\u0011Smoke_ALT1_LOD0\0\u0005\u0008Spark03\0Hull.tga\0Glow_Not_Closed";
        write("mod/Data/Art/Models/Ship.alo", particle);
        String[] used = {"Art/Models/Smoke.alo", "Art/Models/Spark.alo", "Art/Models/Ship_IDLE_00.ala",
                "Art/Models/Walker_Other_Move_01.ala", "Art/Textures/Hull.dds", "Art/Textures/pointer_07.tga",
                "Art/Textures/r_i_button.tga", "Art/Textures/i_sa_hunt.tga", "Art/Textures/movie_12.tga",
                "Art/Textures/scene_12.tga", "Art/Textures/city_night.dds", "Art/Textures/a--b.tga",
                "Art/Textures/after.tga", "Art/Textures/xy.tga", "Audio/We'll_go.wav", "Audio/One (2).wav",
                "Audio/three & four.wav", "Audio/mistyped.wav", "Audio/Spoken_GER.wav"};
        for (String file : used) write("mod/Data/" + file, "");
        for (String file : List.of("commented", "in_comment", "in_block", "in_block2", "town_night")) {
            write("mod/Data/Art/Textures/" + file + ".tga", "");
        }
        // Only its own model names it
        write("mod/Data/Art/Models/Lonely.alo", "\u0006Lonely\0");
        assertEquals("Lonely.alo commented.tga in_block.tga in_block2.tga in_comment.tga town_night.tga unused.tga "
                + "used.tga used_bc.dds", names(check(false, true), Category.UNUSED));
    }

    /** What cannot be read could name every file. */
    @Test
    void reportsNothingUnusedWithoutAllData() throws IOException {
        write("game/Data/MegaFiles.xml", "<Mega_Files><File>Data\\Config.meg</File></Mega_Files>");
        write("game/Data/Config.meg", "damaged");
        assertEquals("", names(check(true, true), Category.UNUSED));
        assertEquals("", names(check(true, true), Category.NOT_LOADED));
    }

    @Test
    void findsMistakesInScripts() {
        assertEquals("Broken.lua", names(check(true, false), Category.SYNTAX));
    }

    @Test
    void checksOnlyWhatIsWanted() {
        List<ModProblem> problems = check(false, false);
        assertFalse(problems.stream().anyMatch(p -> p.category() == Category.UNUSED
                || p.category() == Category.NOT_LOADED || p.category() == Category.SYNTAX));
    }

    @Test
    void findsEveryKindOfMistakeInLua() {
        for (String mistake : List.of("function (", "function f()\n  x = 1\n", "if x then y() ", "x = = 1", "f(1, )",
                "x = 1 end")) {
            assertThrows(ParsingException.class, () -> new EaWLuaParser().parse(mistake), mistake);
        }
        new EaWLuaParser().parse("function f(a)\n  if a then return a end\nend\n");
    }
}
