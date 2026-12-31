package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Finds resources in the loose files of {@code Data} folders, ignoring the case of file and folder names. Archives are
 * not read.
 */
public final class DirectoryResourceProvider implements ResourceProvider {

    private record Listing(long modified, Map<String, File> children) {
    }

    private static final Logger log = Logger.getClientInstance();

    private final File[] dataDirectories;
    private final Map<File, Listing> listings = new ConcurrentHashMap<>();

    /**
     * @param dataDirectories the {@code Data} folders, the one that wins first
     */
    public DirectoryResourceProvider(File... dataDirectories) {
        this.dataDirectories = dataDirectories.clone();
    }

    @Override
    public byte[] read(String path) {
        File file = find(path);
        if (file == null) {
            return null;
        }
        try {
            return Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            log.error(e);
            return null;
        }
    }

    @Override
    public boolean exists(String path) {
        return find(path) != null;
    }

    private File find(String path) {
        String[] segments = path.replace('\\', '/').toLowerCase(Locale.ROOT).split("/+");
        int first = segments.length > 0 && segments[0].isEmpty() ? 1 : 0;
        if (first >= segments.length || !segments[first].equals("data")) {
            return null;
        }
        for (File directory : dataDirectories) {
            File file = directory;
            for (int i = first + 1; i < segments.length && file != null; i++) {
                file = children(file).get(segments[i]);
            }
            if (file != null && file.isFile()) {
                return file;
            }
        }
        return null;
    }

    /** Folders are listed once and again when they changed. */
    private Map<String, File> children(File directory) {
        long modified = directory.lastModified();
        Listing listing = listings.get(directory);
        if (listing == null || listing.modified != modified) {
            Map<String, File> children = new HashMap<>();
            File[] files = directory.listFiles();
            if (files != null) {
                for (File file : files) {
                    children.putIfAbsent(file.getName().toLowerCase(Locale.ROOT), file);
                }
            }
            listing = new Listing(modified, children);
            listings.put(directory, listing);
        }
        return listing.children;
    }
}
