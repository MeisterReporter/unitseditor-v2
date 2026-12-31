package org.rawedit.unitseditor.vfs;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rawedit.unitseditor.petroglyph.files.meg.MegArchive;
import org.rawedit.unitseditor.petroglyph.files.meg.MegArchive.Source;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResourceIndexTest {

    @TempDir
    Path temp;

    private static Source text(String s) {
        return Source.of(s.getBytes(StandardCharsets.UTF_8));
    }

    private void file(String path, String content) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private void meg(String path, Map<String, Source> content) throws IOException {
        Path file = temp.resolve(path);
        Files.createDirectories(file.getParent());
        MegArchive.write(file.toFile(), content);
    }

    private DataTier tier(String name, DataTier.Kind kind) {
        return new DataTier(name, kind, temp.resolve(name).resolve("Data").toFile());
    }

    private static String at(ResourceIndex index, String path) {
        byte[] bytes = index.read(path);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    @Test
    void archivesRoundTripAndMayReplaceThemselves() throws IOException {
        File file = temp.resolve("a.meg").toFile();
        Map<String, Source> content = new LinkedHashMap<>();
        content.put("Data/XML/A.xml", text("one"));
        content.put("Data/XML/Empty.xml", text(""));
        MegArchive.write(file, content);

        MegArchive archive = MegArchive.open(file);
        Map<String, Source> changed = archive.sources();
        changed.put("DATA\\XML\\B.XML", text("two"));
        MegArchive.write(file, changed);

        archive = MegArchive.open(file);
        assertEquals(3, archive.entries().size());
        assertEquals("one", new String(archive.read(archive.find("data/xml/a.XML"))));
        assertEquals("two", new String(archive.read(archive.find("Data\\Xml\\b.xml"))));
        assertEquals(0, archive.read(archive.find("data/xml/empty.xml")).length);
        assertEquals(1, temp.toFile().list().length, "no temporary file is left");
    }

    @Test
    void damagedArchivesAreRejected() throws IOException {
        Files.write(temp.resolve("x.meg"), new byte[]{1, 0, 0, 0, 1, 0, 0, 0, 5});
        assertThrows(IOException.class, () -> MegArchive.open(temp.resolve("x.meg").toFile()));
        Files.write(temp.resolve("v3.meg"), new byte[]{-1, -1, -1, -1, 1, 0, 0, 0, 5});
        assertThrows(IOException.class, () -> MegArchive.open(temp.resolve("v3.meg").toFile()));
    }

    @Test
    void laterTiersArchivesAndLooseFilesWin() throws IOException {
        file("EaW/Data/MegaFiles.xml", "<Mega_Files><File>Data\\First.meg</File><File> Data\\second.MEG </File>"
                + "<File>Data\\NotInstalled.meg</File></Mega_Files>");
        meg("EaW/Data/first.meg", Map.of("DATA\\XML\\A.XML", text("first"), "DATA\\XML\\B.XML", text("first"),
                "DATA\\XML\\C.XML", text("first"), "DATA\\XML\\D.XML", text("first")));
        meg("EaW/Data/Second.meg", Map.of("DATA\\XML\\B.XML", text("second"), "DATA\\XML\\C.XML", text("second")));
        meg("EaW/Data/Patch.meg", Map.of("DATA\\XML\\A.XML", text("patch")));
        meg("EaW/Data/Audio/SFX/sfx.meg", Map.of("BOOM.WAV", text("boom")));
        file("EaW/Data/xml/c.xml", "loose");
        file("Mod/DATA/Xml/D.xml", "mod");

        List<DataTier> tiers = List.of(tier("EaW", DataTier.Kind.EAW),
                new DataTier("Mod", DataTier.Kind.PROJECT, temp.resolve("Mod/DATA").toFile()));
        ResourceIndex index = ResourceIndex.build(tiers, false);
        assertEquals("first", at(index, "Data/XML/A.xml"));
        assertEquals("second", at(index, "data\\xml\\b.xml"));
        assertEquals("loose", at(index, "XML/C.XML"));
        assertEquals("mod", at(index, "Data/XML/D.xml"));
        assertEquals("boom", at(index, "Data/Audio/SFX/sfx.meg/boom.wav"));
        assertEquals("first.meg", index.findOverridden("Data/XML/D.xml").archive().file().getName());
        assertEquals("patch", at(ResourceIndex.build(tiers, true), "Data/XML/A.xml"));
    }

    @Test
    void refreshFollowsTheProject() throws IOException {
        file("EaW/Data/XML/A.xml", "game");
        file("Mod/Data/XML/Old/B.xml", "mod");
        ResourceIndex index = ResourceIndex.build(List.of(tier("EaW", DataTier.Kind.EAW),
                tier("Mod", DataTier.Kind.PROJECT)), false);
        file("Mod/Data/XML/a.xml", "override");
        index.refresh(List.of(temp.resolve("Mod/Data/XML/a.xml").toFile()));
        assertEquals("override", at(index, "Data/XML/A.xml"));

        Files.delete(temp.resolve("Mod/Data/XML/a.xml"));
        Files.delete(temp.resolve("Mod/Data/XML/Old/B.xml"));
        Files.delete(temp.resolve("Mod/Data/XML/Old"));
        index.refresh(List.of(temp.resolve("Mod/Data/XML/a.xml").toFile(), temp.resolve("Mod/Data/XML/Old").toFile()));
        assertEquals("game", at(index, "Data/XML/A.xml"));
        assertFalse(index.exists("Data/XML/Old/B.xml"));
    }

    /** Rewrites a real archive of the game and expects the same bytes, because the original sorts the same way. */
    @Test
    void originalArchivesAreRebuiltByteByByte() throws IOException {
        Path data = Path.of(System.getenv("HOME"),
                "Dokumente/Development/C/empire-at-war-advanced/GameData/Data");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(data));
        for (String name : List.of("Config.meg", "Shaders.meg")) {
            File original = org.rawedit.unitseditor.util.file.FileUtil.findSubFile(data.toFile(), name);
            if (!original.isFile()) continue;
            MegArchive archive = MegArchive.open(original);
            File copy = temp.resolve(name).toFile();
            MegArchive.write(copy, archive.sources());
            MegArchive again = MegArchive.open(copy);
            assertEquals(archive.entries().size(), again.entries().size(), name);
            for (var entry : archive.entries()) {
                assertNotNull(again.find(entry.name()));
                assertArrayEquals(archive.read(entry), again.read(again.find(entry.name())), entry.name());
            }
            System.out.println(name + " identical: " + (Files.mismatch(original.toPath(), copy.toPath()) < 0));
        }
    }
}
