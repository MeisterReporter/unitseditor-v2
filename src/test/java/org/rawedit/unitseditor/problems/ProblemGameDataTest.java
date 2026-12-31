package org.rawedit.unitseditor.problems;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Measures the checks on the original game, where hardly anything should be reported. Needs {@code EAW_INSTALLATION}.
 */
@EnabledIfEnvironmentVariable(named = "EAW_INSTALLATION", matches = ".+")
class ProblemGameDataTest {

    private static ResourceIndex game() {
        File root = new File(System.getenv("EAW_INSTALLATION"));
        return ResourceIndex.build(List.of(new DataTier("EaW", DataTier.Kind.BASE_MOD, new File(root, "GameData/Data")),
                new DataTier("FoC", DataTier.Kind.BASE_MOD, new File(root, "EAWX/Data"))), false);
    }

    @Test
    void theGameUsesItsOwnFiles() {
        ResourceIndex game = game();
        long start = System.currentTimeMillis();
        UsedNames.Names names = new UsedNames().collect(game, UnusedFiles.unusual(game.all()));
        System.out.println(names.words().size() + " names in " + (System.currentTimeMillis() - start) + " ms");
        Map<String, List<String>> unused = new TreeMap<>();
        Map<String, Integer> all = new TreeMap<>();
        UnusedFiles.judge(game, names, game.all()).forEach((location, used) -> {
            String type = UsedNames.typeOf(location.path());
            all.merge(type, 1, Integer::sum);
            if (!used) unused.computeIfAbsent(type, k -> new java.util.ArrayList<>()).add(location.path());
        });
        unused.forEach((type, files) -> System.out.println("UNUSED " + type + " " + files.size() + " of "
                + all.get(type) + ": " + files.stream().sorted().limit(400).toList()));
        assertTrue(names.complete());
        // Leftovers of the developers
        assertTrue(unused.get("alo").size() < all.get("alo") / 8);
        assertTrue(unused.get("dds").size() < all.get("dds") / 12);
        assertTrue(unused.get("ala").size() < 25);
        assertTrue(unused.get("lua").size() < 20);
    }

    /** Looks for the names in another way than the check: what stands in a tag or in a model is used. */
    @Test
    void filesNamedInTheGameAreUsed() throws Exception {
        ResourceIndex game = game();
        Set<String> unused = new java.util.HashSet<>(), wrong = new java.util.TreeSet<>();
        UnusedFiles.judge(game, new UsedNames().collect(game, UnusedFiles.unusual(game.all())), game.all())
                .forEach((location, used) -> {
                    if (!used) unused.add(kind(location.path()) + UsedNames.baseName(location.path()));
                });
        assertTrue(unused.size() > 100);
        java.util.regex.Pattern name = java.util.regex.Pattern.compile("([^<>\\s\\\\/,|\"]+)\\.(alo|tga|dds|wav|mp3|bik)\\b",
                java.util.regex.Pattern.CASE_INSENSITIVE);
        int count = 0;
        for (ResourceLocation file : game.list("Data/XML", "xml")) {
            var match = name.matcher(TextFile.of(file.read()).text().replaceAll("(?s)<!--.*?-->", " "));
            while (match.find()) {
                count++;
                String key = kind(match.group()) + match.group(1).toLowerCase(java.util.Locale.ROOT);
                if (unused.contains(key)) wrong.add(file.fileName() + ": " + match.group());
            }
        }
        for (ResourceLocation model : game.list("Data/Art/Models", "alo")) {
            for (String texture : ModChecker.texturesIn(model.read())) {
                count++;
                if (unused.contains(kind(texture) + UsedNames.baseName(texture))) wrong.add(model.fileName() + ": " + texture);
            }
        }
        System.out.println(count + " names, wrongly unused: " + wrong);
        assertTrue(count > 25000, count + " names");
        assertTrue(wrong.isEmpty(), wrong.toString());
    }

    private static String kind(String path) {
        return switch (UsedNames.typeOf(path)) {
            case "dds", "tga" -> "texture ";
            case "wav", "mp3" -> "sound ";
            default -> UsedNames.typeOf(path) + " ";
        };
    }

    @Test
    void theGameHasFewSyntaxErrors() throws Exception {
        TagValidator validator = new TagValidator(TagValidator.Target.ORIGINAL);
        int errors = 0, files = 0;
        for (ResourceLocation file : game().list("Data/XML", "xml")) {
            String text = TextFile.of(file.read()).text();
            files++;
            for (TagValidator.Finding f : validator.validate(text)) {
                if (f.severity() != TagValidator.Severity.ERROR) continue;
                errors++;
                System.out.println("ERROR " + f.problem() + " " + file.fileName() + " " + f.tag() + " = " + f.value()
                        + " (" + f.suggestion() + ")");
            }
        }
        System.out.println(errors + " errors in " + files + " files");
        assertTrue(files > 500);
        assertTrue(errors < 15, errors + " errors");
    }

    @Test
    void modelsOfTheGameHaveTheirTextures() throws Exception {
        ResourceIndex game = game();
        Set<String> known = new java.util.HashSet<>(), missing = new java.util.TreeSet<>();
        game.list("Data/Art/Textures", null).forEach(l -> known.add(UsedNames.baseName(l.path())));
        int count = 0;
        for (ResourceLocation model : game.list("Data/Art/Models", "alo")) {
            for (String name : ModChecker.texturesIn(model.read())) {
                count++;
                if (!known.contains(UsedNames.baseName(name))) missing.add(model.fileName() + ": " + name);
            }
        }
        System.out.println("TEXTURES missing " + missing.size() + " of " + count + " " + missing);
        assertTrue(count > 1000);
        assertTrue(missing.size() < count / 20, missing.size() + " of " + count);
    }
}
