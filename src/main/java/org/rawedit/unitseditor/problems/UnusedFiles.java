package org.rawedit.unitseditor.problems;

import org.rawedit.unitseditor.docs.DocKind;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds files of the mod that nothing mentions. In doubt a file counts as used: when a script or the game could put its
 * name together, when the name only appears as part of a list the game does not read, and so on. A file that replaces
 * one of the game or of a mod below is never unused, and neither is one the game loads by itself.
 */
public final class UnusedFiles {

    private static final Set<String> TEXTURES = Set.of("dds", "tga");
    private static final Set<String> SOUNDS = Set.of("wav", "mp3");
    /** Sounds and movies exist once per language, the data names them without it. */
    private static final Pattern LANGUAGE = Pattern.compile(
            "_(eng|english|ger|german|fre|french|ita|italian|spa|spanish|pol|polish|rus|russian|jap|japanese|cht|chi|chs|kor|tha)$");
    /** Bump and gloss maps the game looks for next to a texture. */
    private static final Pattern COMPANION = Pattern.compile("_(b|bc|b2|gloss|bump|hcolor)$");
    private static final Pattern NUMBER = Pattern.compile("_?\\d+$");
    private static final Pattern VARIATION = Pattern.compile("(_(alt|lod)\\d+)+$");
    /** Files of these folders are loaded because they are there. */
    private static final List<String> WHOLE_FOLDERS = List.of("data/xml/ai/", "data/xml/enum/", "data/scripts/ai/",
            "data/scripts/freestore/", "data/scripts/evaluators/", "data/scripts/interventional/",
            "data/scripts/miscellaneous/");
    private static final String LOADED_FILE = "/org/rawedit/unitseditor/docs/loaded-by-game.txt";
    /** Names of files the game asks for by itself. */
    private static final Set<String> LOADED = loadedByGame();

    /**
     * @param files    the unused files, sorted by path
     * @param complete false if not everything could be read; there are no files then, because any of them could be used
     */
    public record Result(List<ResourceLocation> files, boolean complete) {
    }

    private final UsedNames used = new UsedNames();

    public Result find(ResourceIndex resources) {
        Set<String> others = new HashSet<>();
        for (ResourceLocation location : resources.all()) {
            if (location.tier().kind() != DataTier.Kind.PROJECT) {
                others.add(withoutType(ResourceIndex.normalize(location.path())));
            }
        }
        DocsService.getInstance().entries().stream().filter(e -> e.kind() == DocKind.FILE)
                .forEach(e -> others.add(withoutType(ResourceIndex.normalize("Data/" + e.name()))));
        List<ResourceLocation> own = resources.all().stream().filter(l -> {
            String path = ResourceIndex.normalize(l.path());
            return l.tier().kind() == DataTier.Kind.PROJECT && l.isLoose() && resources.findOverridden(path) == null
                    && !others.contains(withoutType(path));
        }).toList();
        if (!resources.isComplete()) return new Result(List.of(), false);
        if (own.isEmpty()) return new Result(List.of(), true);
        UsedNames.Names names = used.collect(resources, unusual(own));
        if (!names.complete()) return new Result(List.of(), false);
        List<ResourceLocation> result = new ArrayList<>();
        judge(resources, names, own).forEach((location, isUsed) -> {
            if (!isUsed) result.add(location);
        });
        result.sort(Comparator.comparing(l -> l.path().toLowerCase(Locale.ROOT)));
        return new Result(result, true);
    }

    static Set<String> unusual(Collection<ResourceLocation> files) {
        return files.stream().map(l -> UsedNames.baseName(l.path())).filter(UsedNames::isUnusual)
                .collect(Collectors.toSet());
    }

    /** Whether the names in the data lead to the files. */
    static Map<ResourceLocation, Boolean> judge(ResourceIndex resources, UsedNames.Names names,
                                                Collection<ResourceLocation> files) {
        Set<String> models = new HashSet<>(), maps = new HashSet<>();
        for (ResourceLocation location : resources.all()) {
            String type = UsedNames.typeOf(location.path());
            if (type.equals("alo")) models.add(UsedNames.baseName(location.path()));
            else if (type.equals("ted")) maps.add(UsedNames.baseName(location.path()));
        }
        Map<ResourceLocation, Boolean> result = new HashMap<>();
        for (ResourceLocation file : files) {
            result.put(file, isUsed(ResourceIndex.normalize(file.path()), names, models, maps));
        }
        return result;
    }

    private static Set<String> loadedByGame() {
        try (InputStream in = UnusedFiles.class.getResourceAsStream(LOADED_FILE)) {
            if (in == null) throw new IOException("Missing " + LOADED_FILE);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                    .filter(l -> !l.isEmpty() && !l.startsWith("#")).collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A texture of the mod also replaces one of the other type. */
    private static String withoutType(String path) {
        int dot = path.lastIndexOf('.');
        return dot > 0 && TEXTURES.contains(path.substring(dot + 1)) ? path.substring(0, dot) : path;
    }

    private static boolean isUsed(String path, UsedNames.Names names, Set<String> models, Set<String> maps) {
        String name = UsedNames.baseName(path), type = UsedNames.typeOf(path);
        Set<String> words = names.words();
        // Too short to be found for certain
        if (name.length() < UsedNames.SHORTEST) return true;
        if (words.contains(name) || LOADED.contains(name) || isPutTogether(name, names)) return true;
        // x.dds.tga
        if (!UsedNames.baseName(name).equals(name) && words.contains(UsedNames.baseName(name))) return true;
        if (type.equals("alo")) {
            return names.attached().contains(name) || words.contains(VARIATION.matcher(name).replaceFirst(""));
        }
        // An animation begins with the name of its model, or of the one whose animations another model takes
        if (type.equals("ala")) return hasBeginning(name, models) || hasBeginning(name, words);
        if (TEXTURES.contains(type)) {
            if (words.contains(name + UsedNames.OWN) || maps.contains(name)) return true;
            Matcher companion = COMPANION.matcher(name);
            if (companion.find() && isNamed(name.substring(0, companion.start()), words)) return true;
            // Icons of a faction: Alternate_Icon_Prefix and the usual name
            int prefix = name.indexOf('_') + 1;
            if (prefix > 1 && words.contains(name.substring(0, prefix)) && words.contains(name.substring(prefix))) {
                return true;
            }
            return !path.startsWith("data/art/textures/") || isNumbered(name, words);
        }
        if (SOUNDS.contains(type) || type.equals("bik")) {
            // Or in the language of the original
            String plain = LANGUAGE.matcher(name).replaceFirst("");
            return words.contains(plain) || words.contains(plain + "_eng") || LOADED.contains(plain + "_eng");
        }
        if (type.equals("xml") || type.equals("lua")) return WHOLE_FOLDERS.stream().anyMatch(path::startsWith);
        // The game finds everything else by its folder, or it is not a file of the game
        return true;
    }

    private static boolean isNamed(String name, Set<String> words) {
        return words.contains(name) || words.contains(name + UsedNames.OWN) || LOADED.contains(name);
    }

    /** Pictures in a row: the data names the first one, or what stands in front of the number. */
    private static boolean isNumbered(String name, Set<String> words) {
        Matcher number = NUMBER.matcher(name);
        if (!number.find() || number.start() == 0) return false;
        String plain = name.substring(0, number.start());
        return words.contains(plain) || words.contains(plain + "_") || words.contains(plain + "_00")
                || words.contains(plain + "00") || LOADED.contains(plain + "_00") || LOADED.contains(plain + "00");
    }

    private static boolean isPutTogether(String name, UsedNames.Names names) {
        for (String beginning : names.beginnings()) if (name.startsWith(beginning)) return true;
        for (String middle : names.middles()) if (name.contains(middle)) return true;
        for (String ending : names.endings()) {
            if (name.length() > ending.length() && name.endsWith(ending)
                    && names.words().contains(name.substring(0, name.length() - ending.length()))) return true;
        }
        return false;
    }

    private static boolean hasBeginning(String animation, Set<String> names) {
        for (int end = animation.lastIndexOf('_'); end >= UsedNames.SHORTEST; end = animation.lastIndexOf('_', end - 1)) {
            if (names.contains(animation.substring(0, end))) return true;
        }
        return false;
    }
}
