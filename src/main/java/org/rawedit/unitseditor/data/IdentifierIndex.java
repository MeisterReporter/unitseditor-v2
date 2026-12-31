package org.rawedit.unitseditor.data;

import org.apache.commons.io.FilenameUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.docs.XmlScanner;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.unit.UnitType;
import org.rawedit.unitseditor.util.file.TextFile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Knows where every name of the game's data is defined: XML objects, models, scripts, texts and atlas entries.
 * <p>
 * Names are compared without case, as in the game. A file is replaced as a whole when it is indexed again, so readers on
 * other threads see either its old or its new entries.
 */
public final class IdentifierIndex {

    private static final Logger log = Logger.getClientInstance();

    /** Object kinds with a lookup of their own. An object can be of several kinds, e.g. a projectile is an object too. */
    public enum Kind {
        UNIT, HARDPOINT, PROJECTILE, FACTION,
        /** Everything the game knows as a type of game object, also planets, particles and markers. */
        OBJECT,
        /** A named element inside an object. */
        ABILITY,
        SFX, SPEECH, MUSIC, MOVIE, CAMPAIGN, SURFACE_FX, LIGHTNING, BLOB_MATERIAL, TARGETING_PRIORITIES, TRADE_ROUTE, DECAL,
        TRACK,
        /** Named elements nothing refers to by its kind. */
        OTHER
    }

    /** Elements with a list of their own. All other named ones directly below the root are game objects. */
    private static final Map<String, Kind> OWN_LISTS = Map.ofEntries(
            Map.entry("sfxevent", Kind.SFX), Map.entry("speechevent", Kind.SPEECH), Map.entry("musicevent", Kind.MUSIC),
            Map.entry("hardpoint", Kind.HARDPOINT), Map.entry("faction", Kind.FACTION), Map.entry("movie", Kind.MOVIE),
            Map.entry("campaign", Kind.CAMPAIGN), Map.entry("surfacefx", Kind.SURFACE_FX),
            Map.entry("lightningeffect", Kind.LIGHTNING), Map.entry("material", Kind.BLOB_MATERIAL),
            Map.entry("priority_set", Kind.TARGETING_PRIORITIES), Map.entry("traderoute", Kind.TRADE_ROUTE),
            Map.entry("decal", Kind.DECAL), Map.entry("dynamictrack", Kind.TRACK),
            Map.entry("commandbarcomponent", Kind.OTHER), Map.entry("mousepointer", Kind.OTHER),
            Map.entry("lightsource", Kind.OTHER), Map.entry("tacticalcamera", Kind.OTHER),
            Map.entry("traderouteline", Kind.OTHER), Map.entry("lensflare", Kind.OTHER));
    /** Files whose named elements are no game objects, by their root. */
    private static final Set<String> OTHER_ROOTS = Set.of("guidialogs", "weather_scenarios", "weathermodifies",
            "blackmarketitems", "hero_clashes", "radarmap", "difficulty_adjustments", "starwars3dtextscroll",
            "eventparams", "story");

    private record Definition(Kind kind, String name) {
    }

    private final Map<File, Map<String, List<IdentifierEntry>>> byFile = new ConcurrentHashMap<>();
    private final Map<File, List<Definition>> definitions = new ConcurrentHashMap<>();
    private final Map<Kind, Map<String, List<File>>> byKind = new EnumMap<>(Kind.class);
    /** The element of each object, e.g. {@code SpaceUnit}, by its key. */
    private final Map<String, String> elements = new ConcurrentHashMap<>();
    /** Files that do not belong to the project but to the game or a base mod. */
    private final Set<File> baseFiles = ConcurrentHashMap.newKeySet();
    private final Map<String, List<IdentifierEntry>> base = new ConcurrentHashMap<>();
    private final Function<File, Collection<String>> binaryKeys;

    /**
     * @param binaryKeys the keys of a localization file or texture atlas, which other classes have parsed already
     */
    public IdentifierIndex(Function<File, Collection<String>> binaryKeys) {
        this.binaryKeys = binaryKeys;
        for (Kind kind : Kind.values()) {
            byKind.put(kind, new ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER));
        }
    }

    // -----------
    // Indexing --
    // -----------

    /**
     * Indexes files of the project, replacing what is known about them. Files that do not exist are removed.
     */
    public void index(List<File> files, BiConsumer<Integer, Integer> progress) {
        long start = System.currentTimeMillis();
        int count = 0;
        for (int i = 0; i < files.size(); i++) {
            count += index(files.get(i));
            if (progress != null) progress.accept(i + 1, files.size());
        }
        log.info("Indexing took %dms for %d entries of %d files."
                .formatted(System.currentTimeMillis() - start, count, files.size()));
    }

    /**
     * Indexes files of the game or a base mod. Their names are valid, but the project's own ones are preferred.
     */
    public void indexBase(List<File> files) {
        for (File file : files) {
            baseFiles.add(file);
            index(file);
            for (List<IdentifierEntry> entries : byFile.getOrDefault(file, Map.of()).values()) {
                entries.forEach(this::addBase);
            }
        }
    }

    /**
     * Adds a name of the game or a base mod without reading its file, e.g. a model.
     */
    public void addBase(IdentifierEntry entry) {
        base.computeIfAbsent(entry.key(), k -> new CopyOnWriteArrayList<>()).add(entry);
    }

    private int index(File file) {
        List<IdentifierEntry> entries = new ArrayList<>();
        List<Definition> defined = new ArrayList<>();
        if (file.isFile()) {
            switch (FilenameUtils.getExtension(file.getName()).toLowerCase(Locale.ROOT)) {
                case "xml" -> parseXml(file, entries, defined);
                case "alo" -> entries.add(new IdentifierEntry(file.getName(), -1, file));
                case "lua" -> entries.add(new IdentifierEntry(FilenameUtils.getBaseName(file.getName()), -1, file));
                case "dat", "mtd" -> binaryKeys.apply(file)
                        .forEach(key -> entries.add(new IdentifierEntry(key, -1, file)));
                default -> {
                }
            }
        }
        remove(file);
        if (entries.isEmpty()) return 0;

        Map<String, List<IdentifierEntry>> names = new HashMap<>();
        for (IdentifierEntry entry : entries) {
            names.computeIfAbsent(entry.key(), k -> new ArrayList<>(1)).add(entry);
        }
        byFile.put(file, names);
        definitions.put(file, defined);
        for (Definition d : defined) {
            byKind.get(d.kind).computeIfAbsent(d.name, k -> new CopyOnWriteArrayList<>()).add(file);
        }
        return entries.size();
    }

    private void remove(File file) {
        byFile.remove(file);
        List<Definition> old = definitions.remove(file);
        if (old == null) return;
        for (Definition d : old) {
            byKind.get(d.kind).computeIfPresent(d.name, (name, files) -> {
                files.remove(file);
                return files.isEmpty() ? null : files;
            });
        }
    }

    private record Named(XmlScanner.Element element, String name) {
    }

    /**
     * Collects all elements with a name. Like the game, it reads on behind mistakes that a normal parser refuses.
     */
    private void parseXml(File file, List<IdentifierEntry> entries, List<Definition> defined) {
        String text;
        try {
            text = TextFile.read(file).text();
        } catch (IOException e) {
            log.warning("Cannot read %s: %s".formatted(file.getAbsolutePath(), e.getMessage()));
            return;
        }
        List<Named> found = new ArrayList<>();
        XmlScanner.scan(text, element -> element.attributes().forEach((attribute, name) -> {
            if (attribute.equalsIgnoreCase("Name") && !name.isBlank()) found.add(new Named(element, name.trim()));
        }));
        found.sort(Comparator.comparingInt(named -> named.element.start()));
        int line = 1, position = 0;
        for (Named named : found) {
            for (; position < named.element.start(); position++) if (text.charAt(position) == '\n') line++;
            entries.add(new IdentifierEntry(named.name, line, file));
            for (Kind kind : kindsOf(named.element)) defined.add(new Definition(kind, named.name));
            if (named.element.path().size() == 1) elements.put(IdentifierEntry.key(named.name), named.element.name());
        }
    }

    private static Set<Kind> kindsOf(XmlScanner.Element element) {
        String tag = element.name();
        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        if (UnitType.isType(tag)) kinds.add(Kind.UNIT);
        if (tag.equalsIgnoreCase(Tags.HARDPOINT)) kinds.add(Kind.HARDPOINT);
        if (tag.equalsIgnoreCase(Tags.PROJECTILE)) kinds.add(Kind.PROJECTILE);
        if (tag.equalsIgnoreCase(Tags.FACTION)) kinds.add(Kind.FACTION);
        List<String> path = element.path();
        if (path.size() > 1) {
            kinds.add(Kind.ABILITY);
        } else if (path.size() == 1 && !OTHER_ROOTS.contains(path.getFirst().toLowerCase(Locale.ROOT))) {
            kinds.add(OWN_LISTS.getOrDefault(tag.toLowerCase(Locale.ROOT), Kind.OBJECT));
        }
        return kinds;
    }

    // ---------
    // Lookup --
    // ---------

    /**
     * The definitions of a name in one file.
     */
    public List<IdentifierEntry> find(String name, File file) {
        Map<String, List<IdentifierEntry>> names = byFile.get(file);
        return names == null ? List.of() : names.getOrDefault(IdentifierEntry.key(name), List.of());
    }

    /**
     * The definitions of a name in the game and the base mods.
     */
    public List<IdentifierEntry> findBase(String name) {
        return base.getOrDefault(IdentifierEntry.key(name), List.of());
    }

    /**
     * Where an XML object is defined, the places in the project first.
     */
    public List<IdentifierEntry> definitions(String name) {
        List<IdentifierEntry> own = new ArrayList<>(), game = new ArrayList<>();
        byFile.forEach((file, names) -> {
            List<IdentifierEntry> found = names.get(IdentifierEntry.key(name));
            if (found == null || !file.getName().toLowerCase(Locale.ROOT).endsWith(".xml")) return;
            (baseFiles.contains(file) ? game : own).addAll(found);
        });
        own.addAll(game);
        return own;
    }

    /**
     * The files that define an object of a kind, those of the project first.
     */
    public List<File> files(Kind kind, String name) {
        List<File> files = byKind.get(kind).get(name.trim());
        if (files == null) return List.of();
        List<File> own = files.stream().filter(f -> !baseFiles.contains(f)).toList();
        return own.isEmpty() ? files : own;
    }

    public boolean contains(Kind kind, String name) {
        return byKind.get(kind).containsKey(name.trim());
    }

    /**
     * The element that defines an object, e.g. {@code SpaceUnit}, or null.
     */
    public String elementOf(String name) {
        return elements.get(IdentifierEntry.key(name));
    }

    /**
     * All names of a kind and their files, sorted by name.
     */
    public Map<String, List<File>> all(Kind kind) {
        return byKind.get(kind);
    }

    /**
     * Every named XML object by its name, those of the project first.
     */
    public Map<String, List<IdentifierEntry>> objects() {
        Map<String, List<IdentifierEntry>> own = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, List<IdentifierEntry>> game = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        byFile.forEach((file, names) -> {
            if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".xml")) return;
            Map<String, List<IdentifierEntry>> target = baseFiles.contains(file) ? game : own;
            names.values().forEach(entries -> entries.forEach(
                    e -> target.computeIfAbsent(e.query(), k -> new ArrayList<>(1)).add(e)));
        });
        game.forEach(own::putIfAbsent);
        return own;
    }

    public boolean isBaseFile(File file) {
        return baseFiles.contains(file);
    }
}
