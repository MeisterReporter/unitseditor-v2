package org.rawedit.unitseditor.references;

import org.apache.commons.io.FilenameUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.petroglyph.files.dat.DATFileParser;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Knows every name the game would find: objects, sounds, texts, icons and files of the mod, the mods below it and the
 * game itself. Can be used from any thread.
 */
public final class ReferenceSource {

    private static final Logger log = Logger.getClientInstance();

    static final String ATLAS = "Data/Art/Textures/Mt_commandbar.mtd";

    /**
     * A name that can be used as a value.
     *
     * @param detail its file, text or element, may be empty
     */
    public record Option(String name, String detail) {
    }

    /** The keys of a localization file. The entries of the open project can change at any time. */
    private static final class Texts {
        final DATFile file;
        private Map<String, Integer> positions = Map.of();
        private int size = -1;

        Texts(DATFile file) {
            this.file = file;
        }

        synchronized int indexOf(String key) {
            if (size != file.getTextItemCount()) refresh();
            Integer index = positions.get(key.toUpperCase(Locale.ROOT));
            // Replacing one entry by another does not change the size
            if (index != null && !file.getKey(index).equalsIgnoreCase(key)) {
                refresh();
                index = positions.get(key.toUpperCase(Locale.ROOT));
            }
            return index == null ? -1 : index;
        }

        private void refresh() {
            Map<String, Integer> found = new HashMap<>();
            size = file.getTextItemCount();
            for (int i = 0; i < size; i++) found.putIfAbsent(file.getKey(i).toUpperCase(Locale.ROOT), i);
            positions = found;
        }
    }

    /** The names of the icons without extension. */
    private record IconNames(int count, Set<String> names) {
    }

    private final ResourceIndex resources;
    private final IdentifierIndex names;
    private final Supplier<DATLanguageCollection> ownTexts;
    private final Supplier<Collection<String>> ownIcons;

    private final Map<DATFile, Texts> texts = new WeakHashMap<>();
    /** Localization files of the game and base mods by language. */
    private volatile Map<String, DATFile> baseTexts;
    private volatile List<String> baseIcons;
    private volatile IconNames iconNames;
    private volatile Map<RefKind, Map<String, ResourceLocation>> files;

    /**
     * @param ownTexts the project's localization, whose unsaved entries count too. May give null.
     * @param ownIcons the names in the project's own atlas, or null if it has none
     */
    public ReferenceSource(ResourceIndex resources, IdentifierIndex names, Supplier<DATLanguageCollection> ownTexts,
                           Supplier<Collection<String>> ownIcons) {
        this.resources = resources;
        this.names = names;
        this.ownTexts = ownTexts;
        this.ownIcons = ownIcons;
    }

    public ResourceIndex resources() {
        return resources;
    }

    public IdentifierIndex names() {
        return names;
    }

    /** Forgets the lists of files after some were added or deleted. */
    void filesChanged(Collection<File> changed) {
        files = null;
        baseIcons = null;
        iconNames = null;
        if (changed.stream().anyMatch(f -> f.getName().toLowerCase(Locale.ROOT).endsWith(".dat"))) baseTexts = null;
    }

    // ------------
    // Existence --
    // ------------

    /**
     * Whether a missing name of this kind is certainly a mistake. Without the game's own files nobody can tell.
     */
    public boolean canCheck(RefKind kind) {
        boolean game = resources.tiers().stream().anyMatch(t -> t.data().isDirectory()
                && (t.kind() == DataTier.Kind.EAW || t.kind() == DataTier.Kind.FOC));
        if (!game) return false;
        return switch (kind) {
            case TEXT -> !languages().isEmpty();
            case TEXTURE -> !icons().isEmpty() && !files(kind).isEmpty();
            case MODEL, SCRIPT -> !files(kind).isEmpty();
            default -> !names.all(kind.indexKind()).isEmpty();
        };
    }

    public boolean exists(RefKind kind, String name) {
        return switch (kind) {
            case TEXT -> languages().values().stream().anyMatch(file -> texts(file).indexOf(name) >= 0);
            case TEXTURE -> files(kind).containsKey(baseName(name)) || hasIcon(name);
            case MODEL, SCRIPT -> files(kind).containsKey(baseName(name));
            // Lists such as Starting_Forces mix factions, planets and units
            case OBJECT -> names.contains(kind.indexKind(), name)
                    || names.contains(IdentifierIndex.Kind.FACTION, name);
            default -> names.contains(kind.indexKind(), name);
        };
    }

    /** The kinds of everything with this name. */
    public List<RefKind> kindsOf(String name) {
        List<RefKind> result = new ArrayList<>();
        for (RefKind kind : RefKind.values()) if (exists(kind, name)) result.add(kind);
        return result;
    }

    // ----------
    // Options --
    // ----------

    /**
     * Everything that can be named, sorted by name.
     *
     * @param language of the shown texts, or null
     */
    public List<Option> options(RefKind kind, String language) {
        List<Option> result = new ArrayList<>();
        switch (kind) {
            case TEXT -> {
                Map<String, DATFile> all = languages();
                DATFile file = language == null ? null : all.get(language);
                if (file == null) file = all.getOrDefault("english", all.values().stream().findFirst().orElse(null));
                if (file == null) break;
                Map<String, Option> sorted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for (var entry : new ArrayList<>(file.getEntries())) {
                    sorted.putIfAbsent(entry.key(), new Option(entry.key(), entry.value().replaceAll("\\s+", " ")));
                }
                result.addAll(sorted.values());
            }
            case TEXTURE -> {
                icons().stream().sorted(String.CASE_INSENSITIVE_ORDER).forEach(i -> result.add(new Option(i, "Icon")));
                addFiles(kind, result);
            }
            case MODEL, SCRIPT -> addFiles(kind, result);
            default -> names.all(kind.indexKind()).forEach((name, in) -> {
                String element = kind == RefKind.OBJECT ? names.elementOf(name) : null;
                result.add(new Option(name, element != null ? element : in.isEmpty() ? "" : in.getFirst().getName()));
            });
        }
        return result;
    }

    private void addFiles(RefKind kind, List<Option> result) {
        files(kind).values().stream().sorted(Comparator.comparing(ResourceLocation::fileName, String.CASE_INSENSITIVE_ORDER))
                .forEach(l -> result.add(new Option(kind == RefKind.SCRIPT ? FilenameUtils.getBaseName(l.fileName())
                        : l.fileName(), l.tier().editable() ? "" : l.tier().name())));
    }

    // ----------
    // Content --
    // ----------

    /** The text of a key in every language that has it. */
    public Map<String, String> textsOf(String key) {
        Map<String, String> result = new LinkedHashMap<>();
        languages().forEach((language, file) -> {
            int index = texts(file).indexOf(key);
            if (index >= 0) result.put(language, file.getValue(index));
        });
        return result;
    }

    /** The file of a model, texture or script, or null. */
    public ResourceLocation fileOf(RefKind kind, String name) {
        return kind == RefKind.MODEL || kind == RefKind.TEXTURE || kind == RefKind.SCRIPT
                ? files(kind).get(baseName(name)) : null;
    }

    /** Whether a name is an image of the command bar's atlas. */
    public boolean hasIcon(String name) {
        Collection<String> icons = icons();
        IconNames known = iconNames;
        if (known == null || known.count != icons.size()) {
            Set<String> found = new HashSet<>();
            icons.forEach(icon -> found.add(baseName(icon)));
            iconNames = known = new IconNames(icons.size(), found);
        }
        return known.names.contains(baseName(name));
    }

    /** Where a name leads to, or null. */
    public IdentifierEntry target(RefKind kind, String name, String language) {
        try {
            if (kind == RefKind.TEXT) {
                ResourceLocation found = null;
                for (String wanted : textsOf(name).keySet()) {
                    ResourceLocation file = resources.find("Data/Text/mastertextfile_" + wanted + ".dat");
                    if (file != null && (found == null || wanted.equals(language))) found = file;
                }
                return found == null ? null : new IdentifierEntry(name, -1, ResourceCache.extract(found));
            }
            if (kind == RefKind.TEXTURE && hasIcon(name)) {
                ResourceLocation atlas = resources.find(ATLAS);
                return atlas == null ? null : new IdentifierEntry(name, -1, ResourceCache.extract(atlas));
            }
            if (kind.indexKind() == null) {
                ResourceLocation file = fileOf(kind, name);
                return file == null ? null : new IdentifierEntry(name, -1, ResourceCache.extract(file));
            }
        } catch (IOException e) {
            log.warning("Cannot open " + name + ": " + e.getMessage());
            return null;
        }
        for (File file : names.files(kind.indexKind(), name)) {
            List<IdentifierEntry> entries = names.find(name, file);
            if (!entries.isEmpty()) return entries.getFirst();
        }
        return null;
    }

    // --------
    // Lists --
    // --------

    private synchronized Texts texts(DATFile file) {
        return texts.computeIfAbsent(file, Texts::new);
    }

    /** The localization files the game would load, by language. */
    private Map<String, DATFile> languages() {
        Map<String, DATFile> result = new TreeMap<>(baseTexts());
        DATLanguageCollection own = ownTexts.get();
        if (own != null) for (String language : own.getLanguages()) result.put(language, own.getDAT(language));
        return result;
    }

    private synchronized Map<String, DATFile> baseTexts() {
        Map<String, DATFile> result = baseTexts;
        if (result != null) return result;
        result = new TreeMap<>();
        for (ResourceLocation location : resources.list("Data/Text", "dat")) {
            String name = location.fileName().toLowerCase(Locale.ROOT);
            // Those of the project are in the collection
            if (!name.startsWith("mastertextfile_") || location.tier().editable() && location.isLoose()
                    && ownTexts.get() != null) continue;
            try {
                DATFile file = DATFileParser.parse(location.read(), location.fileName());
                result.put(name.substring("mastertextfile_".length(), name.length() - ".dat".length()), file);
            } catch (IOException e) {
                log.warning("Cannot read " + location.path() + ": " + e.getMessage());
            }
        }
        baseTexts = result;
        return result;
    }

    private Collection<String> icons() {
        Collection<String> own = ownIcons.get();
        if (own != null) return own;
        List<String> result = baseIcons;
        if (result != null) return result;
        byte[] data = resources.read(ATLAS);
        try {
            result = data == null ? List.of() : List.copyOf(MTDFile.read(data).getKeys());
        } catch (IOException e) {
            log.warning("Cannot read " + ATLAS + ": " + e.getMessage());
            result = List.of();
        }
        baseIcons = result;
        return result;
    }

    private Map<String, ResourceLocation> files(RefKind kind) {
        Map<RefKind, Map<String, ResourceLocation>> result = files;
        if (result == null) {
            Map<String, ResourceLocation> models = new HashMap<>(), textures = new HashMap<>(), scripts = new HashMap<>();
            for (ResourceLocation location : resources.all()) {
                String name = location.fileName().toLowerCase(Locale.ROOT);
                Map<String, ResourceLocation> target = name.endsWith(".alo") ? models
                        : name.endsWith(".dds") || name.endsWith(".tga") ? textures
                        : name.endsWith(".lua") ? scripts : null;
                if (target == null) continue;
                // The game takes a .dds before a .tga of the same name
                target.merge(baseName(name), location, (a, b) -> a.fileName().toLowerCase(Locale.ROOT).endsWith(".dds")
                        && b.fileName().toLowerCase(Locale.ROOT).endsWith(".tga") ? a : b);
            }
            result = Map.of(RefKind.MODEL, models, RefKind.TEXTURE, textures, RefKind.SCRIPT, scripts);
            files = result;
        }
        return result.get(kind);
    }

    /** The name without folder and extension in lower case, because the game treats .tga and .dds alike. */
    static String baseName(String name) {
        String file = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).trim()
                .toLowerCase(Locale.ROOT);
        return file.matches(".*\\.(alo|dds|tga|lua)") ? file.substring(0, file.length() - 4) : file;
    }
}
