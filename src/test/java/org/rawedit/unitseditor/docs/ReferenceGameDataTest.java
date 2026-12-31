package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.references.LuaReferences;
import org.rawedit.unitseditor.references.RefKind;
import org.rawedit.unitseditor.references.ReferenceSource;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.GameLocator;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Looks up every reference of the original game, whose folder is given by {@code EAW_INSTALLATION}. Nearly all of them have to exist, or mods would be full of false alarms.
 */
class ReferenceGameDataTest {

    private static ReferenceSource source;
    private static List<File> xml;

    @BeforeAll
    static void load() throws Exception {
        String root = System.getenv("EAW_INSTALLATION");
        Assumptions.assumeTrue(root != null, "EAW_INSTALLATION is not set");
        GameLocator.Installation game = GameLocator.installationAt(new File(root));
        Assumptions.assumeTrue(game != null && game.focData() != null, "No game with its expansion in " + root);
        ResourceIndex resources = ResourceIndex.build(List.of(
                new DataTier("Empire at War", DataTier.Kind.EAW, game.eawData()),
                new DataTier("Forces of Corruption", DataTier.Kind.FOC, game.focData())), false);
        xml = new ArrayList<>();
        for (ResourceLocation location : resources.list("Data/XML", "xml")) xml.add(ResourceCache.extract(location));
        IdentifierIndex names = new IdentifierIndex(f -> List.of());
        names.indexBase(xml);
        source = new ReferenceSource(resources, names, () -> null, () -> null);
    }

    @Test
    void namesOfTheGameExist() throws Exception {
        TagValidator validator = new TagValidator(TagValidator.Target.ORIGINAL).withReferences(() -> source);
        Map<String, Integer> byTag = new TreeMap<>();
        Map<String, String> examples = new TreeMap<>();
        Set<String> names = new TreeSet<>();
        int missing = 0;
        long start = System.nanoTime();
        for (File file : xml) {
            for (TagValidator.Finding f : validator.validate(GameData.read(file.toPath()))) {
                if (f.problem() != TagValidator.Problem.MISSING_REFERENCE) continue;
                missing++;
                names.add(f.value().toLowerCase(Locale.ROOT));
                String key = f.reference() + " " + f.context() + "/" + f.tag();
                byTag.merge(key, 1, Integer::sum);
                examples.merge(key, f.value(), (a, b) -> a.length() > 90 ? a : a + " " + b);
            }
        }
        System.out.printf("%d missing in %d files, %d ms%n", missing, xml.size(), (System.nanoTime() - start) / 1_000_000);
        byTag.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(90)
                .forEach(e -> System.out.println("  " + e.getValue() + "x " + e.getKey() + ": " + examples.get(e.getKey())));
        // Delete src/main/resources/org/rawedit/unitseditor/docs/missing-in-game.txt before writing it again
        String list = System.getenv("EAW_WRITE_MISSING");
        if (list != null) Files.write(Path.of(list), names);
        else assertTrue(missing < 20, missing + " missing names");
    }

    @Test
    void namesInScriptsExist() throws Exception {
        TagValidator validator = new TagValidator(TagValidator.Target.ORIGINAL).withReferences(() -> source);
        Set<String> missing = new TreeSet<>();
        int uses = 0;
        // The installed game only has compiled ones
        List<Path> scripts = new ArrayList<>(GameData.files("Base", "Scripts", ".lua"));
        scripts.addAll(GameData.files("FoC", "Scripts", ".lua"));
        for (Path script : scripts) {
            String text = GameData.read(script);
            uses += LuaReferences.in(text).size();
            for (TagValidator.Finding f : validator.validateLua(text)) missing.add(f.tag() + " " + f.value());
        }
        System.out.println(uses + " names in scripts, missing in: " + missing);
        assertTrue(uses > 1000, uses + " names");
        assertTrue(missing.size() < 10, missing.toString());
    }

    @Test
    void findsNamesOfEveryKind() {
        assertTrue(source.exists(RefKind.OBJECT, "tie_fighter_squadron"));
        assertTrue(source.exists(RefKind.FACTION, "EMPIRE"));
        assertFalse(source.exists(RefKind.OBJECT, "TIE_Fighter_Squadrn"));
        assertEquals("SpaceUnit", source.names().elementOf("Star_Destroyer"));
    }
}
