package org.rawedit.unitseditor.problems;

import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.docs.TagValidator.Finding;
import org.rawedit.unitseditor.docs.TagValidator.Severity;
import org.rawedit.unitseditor.parser.EaWLuaParser;
import org.rawedit.unitseditor.parser.ParsingException;
import org.rawedit.unitseditor.problems.ModProblem.Category;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Checks all files of a mod: XML, scripts, textures of models, and which files nothing uses.
 */
final class ModChecker {

    private record Textures(long size, long changed, Set<String> names) {
    }

    private final Function<String, List<Finding>> xml;
    private final Function<String, List<Finding>> lua;
    private final UnusedFiles unused = new UnusedFiles();
    private volatile boolean unusedUnknown;
    private final Map<File, Textures> textures = new ConcurrentHashMap<>();
    private final ThreadLocal<EaWLuaParser> parser = ThreadLocal.withInitial(EaWLuaParser::new);

    /**
     * @param xml checks the text of an XML file
     * @param lua checks the names in a script
     */
    ModChecker(Function<String, List<Finding>> xml, Function<String, List<Finding>> lua) {
        this.xml = xml;
        this.lua = lua;
    }

    /**
     * @param progress  gets the number of checked files and of all
     * @param cancelled stops the check, the result is incomplete then
     * @return the problems sorted by file and place
     */
    List<ModProblem> check(ResourceIndex resources, boolean syntax, boolean references, boolean findUnused,
                           BiConsumer<Integer, Integer> progress, BooleanSupplier cancelled) {
        List<ResourceLocation> files = resources.all().stream().filter(l -> l.isLoose()
                && l.tier().kind() == DataTier.Kind.PROJECT && isChecked(l)).toList();
        Set<String> known = new HashSet<>();
        if (references) {
            resources.list("Data/Art/Textures", null).forEach(l -> known.add(UsedNames.baseName(l.path())));
        }
        AtomicInteger done = new AtomicInteger();
        List<ModProblem> result = new ArrayList<>(files.parallelStream().flatMap(location -> {
            if (cancelled.getAsBoolean()) return java.util.stream.Stream.empty();
            List<ModProblem> found = check(location, syntax, known);
            progress.accept(done.incrementAndGet(), files.size());
            return found.stream();
        }).toList());
        unusedUnknown = false;
        if (findUnused && !cancelled.getAsBoolean()) {
            UnusedFiles.Result found = unused.find(resources);
            unusedUnknown = !found.complete();
            for (ResourceLocation location : found.files()) {
                String type = UsedNames.typeOf(location.path());
                boolean notLoaded = type.equals("xml") || type.equals("lua");
                result.add(new ModProblem(location.file(), 0, 0, notLoaded ? Severity.WARNING : Severity.INFO,
                        notLoaded ? Category.NOT_LOADED : Category.UNUSED, null, null));
            }
        }
        result.sort(Comparator.comparing((ModProblem p) -> p.file().getPath().toLowerCase(Locale.ROOT))
                .thenComparingInt(ModProblem::line).thenComparingInt(ModProblem::column));
        return result;
    }

    /** Whether the last check could not tell which files are unused, because some data could not be read. */
    boolean isUnusedUnknown() {
        return unusedUnknown;
    }

    private static boolean isChecked(ResourceLocation location) {
        String path = ResourceIndex.normalize(location.path());
        return path.startsWith("data/xml/") && path.endsWith(".xml")
                || path.startsWith("data/scripts/") && path.endsWith(".lua")
                || path.startsWith("data/art/models/") && path.endsWith(".alo");
    }

    private List<ModProblem> check(ResourceLocation location, boolean syntax, Set<String> knownTextures) {
        File file = location.file();
        try {
            return switch (UsedNames.typeOf(location.path())) {
                case "xml" -> {
                    String text = TextFile.of(location.read()).text();
                    yield problems(file, text, xml.apply(text));
                }
                case "lua" -> checkLua(file, location.read(), syntax);
                default -> missingTextures(location, knownTextures);
            };
        } catch (IOException | RuntimeException e) {
            return List.of(new ModProblem(file, 0, 0, Severity.ERROR, Category.UNREADABLE, null,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private List<ModProblem> checkLua(File file, byte[] bytes, boolean syntax) {
        if (bytes.length > 0 && bytes[0] == 0x1B) return List.of(); // Compiled
        String text = TextFile.of(bytes).text();
        List<ModProblem> result = new ArrayList<>(problems(file, text, lua.apply(text)));
        if (syntax) {
            try {
                parser.get().parse(text);
            } catch (ParsingException e) {
                String message = e.getMessage().replaceFirst("^line \\d+:\\d+ ", "");
                result.add(new ModProblem(file, e.getLine(), Math.max(0, e.getCharPositionInLine()), Severity.ERROR,
                        Category.SYNTAX, null, message));
            }
        }
        return result;
    }

    private static List<ModProblem> problems(File file, String text, List<Finding> findings) {
        List<ModProblem> result = new ArrayList<>();
        int line = 1, start = 0;
        for (Finding finding : findings) {
            // The findings are sorted by place
            for (int next = text.indexOf('\n', start); next >= 0 && next < finding.offset();
                 next = text.indexOf('\n', start)) {
                line++;
                start = next + 1;
            }
            Category category = switch (finding.problem()) {
                case WRONG_TYPE, NOT_CLOSED, NOT_OPEN -> Category.SYNTAX;
                case MISSING_REFERENCE -> Category.REFERENCE;
                case UNKNOWN_TAG, OTHER_CONTEXT, UNKNOWN_VALUE, EAW_ADVANCED_ONLY, IGNORED -> Category.CONTENT;
            };
            result.add(new ModProblem(file, line, Math.max(0, finding.offset() - start), finding.severity(), category,
                    finding, null));
        }
        return result;
    }

    private List<ModProblem> missingTextures(ResourceLocation model, Set<String> known) throws IOException {
        if (known.isEmpty()) return List.of();
        File file = model.file();
        Textures used = textures.get(file);
        if (used == null || used.size != file.length() || used.changed != file.lastModified()) {
            used = new Textures(file.length(), file.lastModified(), texturesIn(model.read()));
            textures.put(file, used);
        }
        List<ModProblem> result = new ArrayList<>();
        for (String name : used.names) {
            if (known.contains(UsedNames.baseName(name))) continue;
            result.add(new ModProblem(file, 0, 0, Severity.WARNING, Category.REFERENCE, null, name));
        }
        return result;
    }

    /** The names of textures in a model or particle file. */
    static Set<String> texturesIn(byte[] model) {
        Set<String> result = new LinkedHashSet<>();
        for (int i = 3; i < model.length; i++) {
            if (i + 1 < model.length && model[i + 1] != 0) continue;
            String end = new String(model, i - 3, 4, java.nio.charset.StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
            if (!end.equals(".tga") && !end.equals(".dds")) continue;
            int start = i - 3;
            // In front of the name stands its length including the zero, which can look like a character
            while (start > 0 && model[start - 1] > 0x20 && (model[start - 1] & 0xFF) != i + 2 - start) start--;
            if (start < i - 3) {
                result.add(new String(model, start, i + 1 - start, java.nio.charset.StandardCharsets.ISO_8859_1));
            }
        }
        return result;
    }
}
