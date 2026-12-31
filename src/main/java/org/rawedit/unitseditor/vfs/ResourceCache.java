package org.rawedit.unitseditor.vfs;

import org.rawedit.logging.Logger;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gives resources from archives a file on disk, because editors and parsers work with files.
 * <p>
 * The copies live in {@code ~/.ue/cache/archives}, in a folder per archive and modification date, so that an updated
 * game does not leave old copies in use. They are only written when somebody opens them. Nothing in the cache may be
 * edited; to change such a file, copy it into the project with {@link #copyToProject}.
 */
public final class ResourceCache {

    private static final Logger log = Logger.getClientInstance();
    private static final Path ROOT = Path.of(System.getProperty("user.home"), ".ue", "cache", "archives");

    /** Which resource a file of the cache stands for, also for those that were not extracted yet. */
    private static final Map<File, ResourceLocation> known = new ConcurrentHashMap<>();

    private ResourceCache() {
    }

    /**
     * The file of a resource. For an archive entry this is the place in the cache, which may not exist before
     * {@link #ensure} is called with it.
     */
    public static File fileOf(ResourceLocation location) {
        if (location.isLoose()) return location.file();
        File archive = location.archive().file();
        String folder = archive.getName() + "-" + Integer.toHexString(archive.getAbsolutePath().hashCode())
                + "-" + Long.toHexString(archive.lastModified());
        Path base = ROOT.resolve(folder).normalize();
        Path file = base.resolve(location.path()).normalize();
        // Names come from a file that anybody can publish
        if (!file.startsWith(base)) file = base.resolve(location.fileName().replace("..", "_"));
        known.put(file.toFile(), location);
        return file.toFile();
    }

    /**
     * Extracts a resource if necessary.
     *
     * @return an existing file
     */
    public static File extract(ResourceLocation location) throws IOException {
        File file = fileOf(location);
        if (!location.isLoose() && (!file.isFile() || file.length() != location.size())) {
            Files.createDirectories(file.getParentFile().toPath());
            Path temporary = Files.createTempFile(file.getParentFile().toPath(), "extract", ".tmp");
            try {
                Files.write(temporary, location.read());
                Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        return file;
    }

    /**
     * Makes sure that a file handed out by {@link #fileOf} exists. Does nothing for any other file.
     */
    public static void ensure(File file) {
        ResourceLocation location = known.get(file);
        if (location == null) return;
        try {
            extract(location);
        } catch (IOException e) {
            log.error("Cannot extract " + location.path() + " from " + location.archive().file());
            log.error(e);
        }
    }

    /**
     * The resource a file of the cache stands for, or {@code null}.
     */
    public static ResourceLocation locationOf(File file) {
        return known.get(file);
    }

    public static boolean contains(File file) {
        return file.toPath().toAbsolutePath().normalize().startsWith(ROOT);
    }

    /**
     * Copies a resource of a lower tier into the project, where it takes precedence and can be edited.
     *
     * @return the file in the project
     *
     * @throws IOException if it exists already or cannot be written
     */
    public static File copyToProject(ResourceLocation location, File projectData) throws IOException {
        String[] parts = location.path().substring("Data/".length()).split("/");
        File target = org.rawedit.unitseditor.util.file.FileUtil.findSubFile(projectData, parts);
        if (!target.toPath().normalize().startsWith(projectData.toPath().normalize())) {
            throw new IOException("Invalid path: " + location.path());
        }
        Files.createDirectories(target.getParentFile().toPath());
        Files.write(target.toPath(), location.read(), java.nio.file.StandardOpenOption.CREATE_NEW,
                java.nio.file.StandardOpenOption.WRITE);
        return target;
    }
}
