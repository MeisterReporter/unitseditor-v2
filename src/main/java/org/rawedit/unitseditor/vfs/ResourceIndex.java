package org.rawedit.unitseditor.vfs;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.meg.MegArchive;
import org.rawedit.unitseditor.petroglyph.files.meg.MegEntry;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Answers which file the game gets for a path, across the base game, Forces of Corruption, base mods and the project.
 * <p>
 * The tiers are indexed in ascending priority, and within a tier in the order of the original game:
 * <ol>
 *     <li>the archives listed in {@code megafiles.xml}, in that order (missing ones are skipped)</li>
 *     <li>optionally the unlisted archives in {@code Data}, patches first</li>
 *     <li>the sound archives below {@code Data/Audio}, which the game loads regardless of the manifest</li>
 *     <li>the loose files, so a loose file always beats an archive of the same tier</li>
 * </ol>
 * Every later entry replaces an earlier one of the same path. Paths are compared without case and with either separator.
 * The index can be read from any thread.
 */
public final class ResourceIndex implements ResourceProvider {

    private static final Logger log = Logger.getClientInstance();

    private static final String MANIFEST = "megafiles.xml";
    private static final List<String> PATCHES = List.of("patch.meg", "patch2.meg", "64patch.meg");

    private final List<DataTier> tiers;
    private final boolean unlistedArchives;
    private final List<MegArchive> archives = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, ResourceLocation> index = new ConcurrentHashMap<>();
    /** Everything the project's own loose files hide, so that a deleted override brings the original back. */
    private final Map<String, ResourceLocation> below = new ConcurrentHashMap<>();

    private volatile boolean complete = true;

    private ResourceIndex(List<DataTier> tiers, boolean unlistedArchives) {
        this.tiers = List.copyOf(tiers);
        this.unlistedArchives = unlistedArchives;
    }

    /**
     * Indexes the given tiers. A tier without a {@code Data} folder and damaged archives are skipped with a message.
     *
     * @param tiers            the tiers in ascending priority
     * @param unlistedArchives whether archives count that {@code megafiles.xml} does not list; the game ignores them
     */
    public static ResourceIndex build(List<DataTier> tiers, boolean unlistedArchives) {
        long start = System.currentTimeMillis();
        ResourceIndex result = new ResourceIndex(tiers, unlistedArchives);
        for (DataTier tier : tiers) {
            if (!tier.data().isDirectory()) {
                log.warning("No data folder for " + tier.name() + ": " + tier.data());
                result.complete = false;
                continue;
            }
            result.indexArchives(tier);
            result.indexLooseFiles(tier, tier.data().toPath());
        }
        log.info("Indexed %d resources of %d tiers and %d archives in %d ms.".formatted(result.index.size(),
                tiers.size(), result.archives.size(), System.currentTimeMillis() - start));
        return result;
    }

    // -----------
    // Indexing --
    // -----------

    private void indexArchives(DataTier tier) {
        for (File file : tierArchives(tier.data(), unlistedArchives)) indexArchive(tier, file, "");

        File audio = FileUtil.findSubFile(tier.data(), "Audio");
        if (!audio.isDirectory()) return;
        List<File> sounds = new ArrayList<>(FileUtil.listFilesRecursively(audio, "meg"));
        sounds.sort(Comparator.comparing(f -> f.getPath().toLowerCase(Locale.ROOT)));
        for (File file : sounds) {
            // Sound archives hold bare file names, so their entries lie below the archive's own path
            String prefix = "Data/" + tier.data().toPath().relativize(file.toPath()).toString().replace('\\', '/');
            indexArchive(tier, file, prefix + "/");
        }
    }

    private void indexArchive(DataTier tier, File file, String prefix) {
        try {
            MegArchive archive = MegArchive.open(file);
            archives.add(archive);
            for (MegEntry entry : archive.entries()) {
                String path = entry.path();
                if (!path.regionMatches(true, 0, "data/", 0, 5)) path = prefix.isEmpty() ? "Data/" + path : prefix + path;
                put(new ResourceLocation(path, tier, null, archive, entry));
            }
        } catch (IOException e) {
            log.warning("Skipped archive: " + e.getMessage());
            complete = false;
        }
    }

    /**
     * The archives of a tier in the order the game reads them, without the sound archives.
     */
    public static List<File> tierArchives(File data, boolean unlisted) {
        Set<File> result = new LinkedHashSet<>();
        File manifest = FileUtil.findSubFile(data, MANIFEST);
        if (manifest.isFile()) {
            try {
                Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(org.rawedit.unitseditor.util.file.TextFile.xml(manifest));
                NodeList files = document.getElementsByTagName("File");
                for (int i = 0; i < files.getLength(); i++) {
                    String[] parts = files.item(i).getTextContent().trim().split("[/\\\\]+");
                    // The manifest's paths start at the parent of the data folder
                    int from = parts.length > 1 && parts[0].equalsIgnoreCase("data") ? 1 : 0;
                    File file = FileUtil.findSubFile(data, Arrays.copyOfRange(parts, from, parts.length));
                    if (file.isFile()) result.add(file);
                }
            } catch (Exception e) {
                log.warning("Cannot read " + manifest + ": " + e.getMessage());
            }
        }
        if (unlisted) {
            File[] others = data.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".meg"));
            if (others != null) {
                Arrays.stream(others)
                        .sorted(Comparator.<File>comparingInt(f -> {
                            int patch = PATCHES.indexOf(f.getName().toLowerCase(Locale.ROOT));
                            return patch < 0 ? PATCHES.size() : patch;
                        }).thenComparing(f -> f.getName().toLowerCase(Locale.ROOT)))
                        .forEach(result::add);
            }
        }
        return new ArrayList<>(result);
    }

    private void indexLooseFiles(DataTier tier, Path folder) {
        try {
            Files.walkFileTree(folder, EnumSet.of(FileVisitOption.FOLLOW_LINKS), 32, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                    // Version control and editor folders are no game data
                    boolean hidden = !dir.equals(folder) && dir.getFileName().toString().startsWith(".");
                    return hidden ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (attributes.isRegularFile()) put(loose(tier, file));
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            log.warning("Cannot index " + folder + ": " + e.getMessage());
        }
    }

    private static ResourceLocation loose(DataTier tier, Path file) {
        String path = "Data/" + tier.data().toPath().relativize(file).toString().replace('\\', '/');
        return new ResourceLocation(path, tier, file.toFile(), null, null);
    }

    private void put(ResourceLocation location) {
        String key = normalize(location.path());
        ResourceLocation old = index.put(key, location);
        if (old != null && location.isLoose() && location.tier().editable() && !old.equals(location)
                && !(old.isLoose() && old.tier().editable())) {
            below.put(key, old);
        }
    }

    /**
     * Updates the index after files of the project changed on disk.
     *
     * @param files created, changed or deleted files and folders
     */
    public void refresh(Collection<File> files) {
        DataTier project = tiers.isEmpty() ? null : tiers.getLast();
        if (project == null || !project.editable()) return;
        Path root = project.data().toPath().toAbsolutePath().normalize();
        for (File file : files) {
            Path path = file.toPath().toAbsolutePath().normalize();
            if (!path.startsWith(root) || path.equals(root)) continue;
            if (Files.isDirectory(path)) {
                indexLooseFiles(project, path);
            } else if (Files.isRegularFile(path)) {
                put(new ResourceLocation("Data/" + root.relativize(path).toString().replace('\\', '/'), project,
                        path.toFile(), null, null));
            } else {
                String key = normalize("Data/" + root.relativize(path));
                remove(key);
                // It may have been a folder
                index.keySet().stream().filter(k -> k.startsWith(key + "/")).toList().forEach(this::remove);
            }
        }
    }

    private void remove(String key) {
        ResourceLocation current = index.get(key);
        if (current == null || !current.isLoose() || !current.tier().editable() || current.file().exists()) return;
        ResourceLocation original = below.remove(key);
        if (original != null) index.put(key, original);
        else index.remove(key);
    }

    // ---------
    // Lookup --
    // ---------

    /**
     * The location the game would load, or {@code null}.
     */
    public ResourceLocation find(String path) {
        return path == null ? null : index.get(normalize(path));
    }

    /**
     * What a loose file of the project replaces, or {@code null} if it replaces nothing.
     */
    public ResourceLocation findOverridden(String path) {
        return below.get(normalize(path));
    }

    @Override
    public byte[] read(String path) {
        ResourceLocation location = find(path);
        if (location == null) return null;
        try {
            return location.read();
        } catch (IOException e) {
            log.warning("Cannot read " + path + ": " + e.getMessage());
            return null;
        }
    }

    @Override
    public boolean exists(String path) {
        return find(path) != null;
    }

    /**
     * All resources below a folder, sorted by path.
     *
     * @param folder    e.g. {@code Data/XML}
     * @param extension without a dot, or {@code null} for every file
     */
    public List<ResourceLocation> list(String folder, String extension) {
        String prefix = normalize(folder) + "/";
        String suffix = extension == null || extension.isEmpty() ? "" : "." + extension.toLowerCase(Locale.ROOT);
        return index.entrySet().stream()
                .filter(e -> e.getKey().startsWith(prefix) && e.getKey().endsWith(suffix))
                .sorted(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .toList();
    }

    public Collection<ResourceLocation> all() {
        return Collections.unmodifiableCollection(index.values());
    }

    /** False if a folder or an archive could not be read, so that files are missing here. */
    public boolean isComplete() {
        return complete;
    }

    public List<DataTier> tiers() {
        return tiers;
    }

    public int size() {
        return index.size();
    }

    /**
     * The form in which paths are compared: lower case, forward slashes, starting with {@code data/}.
     */
    public static String normalize(String path) {
        String result = path.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        while (result.startsWith("./") || result.startsWith("/")) result = result.substring(result.indexOf('/') + 1);
        while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
        return result.equals("data") || result.startsWith("data/") ? result : "data/" + result;
    }
}
