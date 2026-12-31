package org.rawedit.unitseditor.data;

import org.apache.commons.io.FilenameUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.unit.UnitType;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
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

    /** Object kinds with a lookup of their own. */
    public enum Kind {UNIT, HARDPOINT, PROJECTILE, FACTION}

    private record Definition(Kind kind, String name) {
    }

    private final Map<File, Map<String, List<IdentifierEntry>>> byFile = new ConcurrentHashMap<>();
    private final Map<File, List<Definition>> definitions = new ConcurrentHashMap<>();
    private final Map<Kind, Map<String, List<File>>> byKind = new EnumMap<>(Kind.class);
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

    private static void parseXml(File file, List<IdentifierEntry> entries, List<Definition> defined) {
        DefaultHandler handler = new DefaultHandler() {
            private Locator locator;

            @Override
            public void setDocumentLocator(Locator locator) {
                this.locator = locator;
            }

            @Override
            public InputSource resolveEntity(String publicId, String systemId) {
                // Never follow references out of a mod's file
                return new InputSource(new StringReader(""));
            }

            @Override
            public void startElement(String uri, String localName, String qName, Attributes attributes) {
                String name = attributes.getValue("Name");
                if (name == null) name = attributes.getValue("name");
                if (name == null || name.isBlank()) return;
                name = name.trim();
                entries.add(new IdentifierEntry(name, locator != null ? locator.getLineNumber() : -1, file));
                Kind kind = kindOf(qName);
                if (kind != null) defined.add(new Definition(kind, name));
            }

            @Override
            public void fatalError(org.xml.sax.SAXParseException e) throws SAXException {
                throw e;
            }
        };
        try {
            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.newSAXParser().parse(org.rawedit.unitseditor.util.file.TextFile.xml(file), handler);
        } catch (ParserConfigurationException | IOException | SAXException e) {
            // What was read before the error stays valid
            log.warning("Cannot parse %s completely: %s".formatted(file.getAbsolutePath(), e.getMessage()));
        }
    }

    private static Kind kindOf(String tag) {
        if (UnitType.isType(tag)) return Kind.UNIT;
        if (tag.equalsIgnoreCase(Tags.HARDPOINT)) return Kind.HARDPOINT;
        if (tag.equalsIgnoreCase(Tags.PROJECTILE)) return Kind.PROJECTILE;
        if (tag.equalsIgnoreCase(Tags.FACTION)) return Kind.FACTION;
        return null;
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
