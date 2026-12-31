package org.rawedit.unitseditor.problems;

import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Every word in the data that could name a file, without folder and extension and in lower case: in XML, scripts,
 * dialog texts, icon lists, effects, models, particles and maps. Remembers what is in a file until it changes.
 */
final class UsedNames {

    /**
     * What the files mention.
     *
     * @param words      whole names
     * @param beginnings with these a script begins names it puts together, e.g. {@code "movie_" .. number}
     * @param middles    these are within names a script puts together
     * @param endings    with these a script ends names it puts together
     * @param attached   particles attached to models, without a number at the end of their name
     * @param complete   false if a file could not be read, so that names can be missing
     */
    record Names(Set<String> words, Set<String> beginnings, Set<String> middles, Set<String> endings,
                 Set<String> attached, boolean complete) {

        private static Names empty(boolean parallel) {
            return parallel ? new Names(ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet(),
                    ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet(), ConcurrentHashMap.newKeySet(), true)
                    : new Names(new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>(), true);
        }

        private void addAll(Names other) {
            words.addAll(other.words);
            beginnings.addAll(other.beginnings);
            middles.addAll(other.middles);
            endings.addAll(other.endings);
            attached.addAll(other.attached);
        }
    }

    private static final Pattern XML_COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern WORD_END = Pattern.compile("[\\s,;|<>\"'=()]+");
    private static final Pattern VALUE_END = Pattern.compile("[<>\"',|\\n]+");
    private static final Set<String> TEXTS = Set.of("xml", "lua", "txt", "fx", "fxh", "ini");
    /** These hold names as plain characters between binary data. */
    private static final Set<String> BINARIES = Set.of("alo", "ted", "mtd", "fxo");
    /** The game cuts this from the name of an attached particle. */
    private static final Pattern VARIATION = Pattern.compile("_(alt|lod).*$");
    private static final Pattern NUMBER = Pattern.compile("_?\\d+$");
    private static final Pattern PLAIN = Pattern.compile("[a-z0-9_-]+");
    /** Shorter names appear in binary data by accident. */
    static final int SHORTEST = 4;

    /** Behind a name that only the model of this name contains. */
    static final String OWN = "|own";

    /** @param searched the unusual names that were looked for in the file */
    private record Cached(long size, long changed, String tier, Set<String> searched, Names names) {
    }

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    /** Whether a name can contain characters that separate names in the data, so that it must be searched as a whole. */
    static boolean isUnusual(String name) {
        return !PLAIN.matcher(name).matches();
    }

    /**
     * Collects the names in all files the game would load.
     *
     * @param unusual names for which {@link #isUnusual} is true
     */
    Names collect(ResourceIndex resources, Set<String> unusual) {
        Names result = Names.empty(true);
        AtomicBoolean complete = new AtomicBoolean(true);
        Collection<ResourceLocation> all = resources.all();
        Set<String> searched = Set.copyOf(unusual);
        all.parallelStream().forEach(location -> {
            String type = typeOf(location.path());
            if (!TEXTS.contains(type) && !BINARIES.contains(type)) return;
            try {
                result.addAll(namesIn(location, type, searched));
            } catch (IOException | RuntimeException e) {
                complete.set(false);
            }
        });
        return new Names(result.words, result.beginnings, result.middles, result.endings, result.attached,
                complete.get());
    }

    private Names namesIn(ResourceLocation location, String type, Set<String> unusual) throws IOException {
        String key = ResourceIndex.normalize(location.path());
        long changed = location.isLoose() ? location.file().lastModified() : 0;
        Cached known = cache.get(key);
        if (known != null && known.size == location.size() && known.changed == changed
                && known.tier.equals(location.tier().name()) && known.searched.containsAll(unusual)) return known.names;
        byte[] bytes = location.read();
        Names names = Names.empty(false);
        // Compiled scripts hold their strings like the other binary files
        if (TEXTS.contains(type) && !(bytes.length > 0 && bytes[0] == 0x1B)) {
            inText(TextFile.of(bytes).text(), type, names, unusual);
        } else {
            inBinary(bytes, names, unusual);
            // Meshes often have the name of their model, which does not make the model used
            String own = baseName(location.path());
            names.attached.remove(own);
            if (type.equals("alo") && names.words.remove(own)) names.words.add(own + OWN);
        }
        cache.put(key, new Cached(location.size(), changed, location.tier().name(), unusual, names));
        return names;
    }

    // --------
    // Texts --
    // --------

    static void inText(String text, String type, Names names, Set<String> unusual) {
        if (type.equals("xml")) {
            text = XML_COMMENT.matcher(text).replaceAll(" ").replace("&apos;", "'").replace("&amp;", "&");
        } else if (type.equals("lua")) {
            text = withoutComments(text, names);
        }
        for (String word : WORD_END.split(text)) add(names.words, word);
        // File names can contain spaces
        for (String value : VALUE_END.split(text)) if (value.strip().contains(" ")) add(names.words, value.strip());
        if (unusual.isEmpty()) return;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String name : unusual) if (containsWhole(lower, name)) names.words.add(name);
    }

    private static boolean containsWhole(String text, String name) {
        for (int i = text.indexOf(name); i >= 0; i = text.indexOf(name, i + 1)) {
            int end = i + name.length();
            if ((i == 0 || !isOfName(text.charAt(i - 1))) && (end == text.length() || !isOfName(text.charAt(end)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOfName(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /** The code of a script. Two hyphens within a string are no comment. Also finds the parts of put together names. */
    static String withoutComments(String text, Names names) {
        StringBuilder code = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '-' && text.startsWith("--", i)) {
                int end = endOfBlock(text, i + 2);
                if (end < 0) end = text.indexOf('\n', i);
                i = end < 0 ? text.length() : end;
                code.append(' ');
            } else if (c == '"' || c == '\'') {
                int end = i + 1;
                while (end < text.length() && text.charAt(end) != c && text.charAt(end) != '\n') {
                    end += text.charAt(end) == '\\' ? 2 : 1;
                }
                end = Math.min(end, text.length());
                part(text, code, i + 1, end, names);
                int next = Math.min(end + 1, text.length());
                code.append(text, i, next);
                i = next;
            } else {
                int end = c == '[' ? endOfBlock(text, i) : -1;
                if (end < 0) end = i + 1;
                code.append(text, i, end);
                i = end;
            }
        }
        return code.toString();
    }

    /** The end of {@code [[…]]} or {@code [==[…]==]}, or -1 if there is none at the place. */
    private static int endOfBlock(String text, int start) {
        if (start >= text.length() || text.charAt(start) != '[') return -1;
        int level = start + 1;
        while (level < text.length() && text.charAt(level) == '=') level++;
        if (level >= text.length() || text.charAt(level) != '[') return -1;
        String close = "]" + "=".repeat(level - start - 1) + "]";
        int end = text.indexOf(close, level + 1);
        return end < 0 ? text.length() : end + close.length();
    }

    private static void part(String text, StringBuilder before, int start, int end, Names names) {
        String part = text.substring(start, end).toLowerCase(Locale.ROOT);
        part = part.substring(Math.max(part.lastIndexOf('/'), part.lastIndexOf('\\')) + 1);
        int format = part.indexOf('%');
        if (format >= 0) {
            if (format >= SHORTEST) names.beginnings.add(part.substring(0, format));
            return;
        }
        int next = end + 1, last = before.length() - 1;
        while (next < text.length() && Character.isWhitespace(text.charAt(next))) next++;
        while (last >= 0 && Character.isWhitespace(before.charAt(last))) last--;
        boolean goesOn = text.startsWith("..", next);
        boolean continues = last > 0 && before.charAt(last) == '.' && before.charAt(last - 1) == '.';
        if (goesOn && continues) {
            if (part.length() >= SHORTEST) names.middles.add(part);
        } else if (goesOn) {
            if (part.length() >= SHORTEST) names.beginnings.add(part);
        } else if (continues && !part.isEmpty()) {
            names.endings.add(baseName(part));
        }
    }

    // --------------
    // Binary data --
    // --------------

    /** Readable characters in a row with a zero behind them, as all strings in these files end. */
    static void inBinary(byte[] bytes, Names names, Set<String> unusual) {
        int start = -1;
        for (int i = 0; i <= bytes.length; i++) {
            boolean readable = i < bytes.length && bytes[i] >= 0x20 && bytes[i] < 0x7F;
            if (readable && start < 0) start = i;
            if (!readable && start >= 0) {
                if (i - start >= SHORTEST && (i == bytes.length || bytes[i] == 0)) {
                    String text = new String(bytes, start, i - start, StandardCharsets.ISO_8859_1);
                    // The kind and the length in front of a string can be readable characters as well
                    for (int from = 0; from <= 2 && text.length() - from >= SHORTEST; from++) {
                        addOfModel(names, text.substring(from));
                    }
                }
                start = -1;
            }
        }
        String all = null;
        for (String name : unusual) {
            if (name.chars().allMatch(c -> c < 0x7F)) continue;
            if (all == null) all = new String(bytes, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT);
            String unicode = new String(name.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
            if (all.contains(name) || all.contains(unicode.toLowerCase(Locale.ROOT))) names.words.add(name);
        }
    }

    private static void addOfModel(Names names, String text) {
        add(names.words, text);
        if (text.indexOf('.') >= 0 || text.length() > 200) return;
        String name = text.toLowerCase(Locale.ROOT);
        String plain = VARIATION.matcher(name).replaceFirst("");
        if (!plain.equals(name)) names.attached.add(plain);
        String withoutNumber = NUMBER.matcher(plain).replaceFirst("");
        if (!withoutNumber.equals(plain) && withoutNumber.length() >= SHORTEST) names.attached.add(withoutNumber);
    }

    private static void add(Set<String> names, String word) {
        if (word.length() < 2 || word.length() > 200) return;
        String name = baseName(word);
        names.add(name);
        // A mistyped extension
        int dot = name.indexOf('.');
        if (dot > 1) names.add(name.substring(0, dot));
    }

    /** {@code Data\Art\Models\X-Wing.ALO} gives {@code x-wing}. */
    static String baseName(String path) {
        String name = path.substring(Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1);
        int dot = name.lastIndexOf('.');
        if (dot > 0 && name.length() - dot <= 4) name = name.substring(0, dot);
        return name.toLowerCase(Locale.ROOT);
    }

    static String typeOf(String path) {
        return path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }
}
