package org.rawedit.unitseditor.docs.core;

import org.rawedit.logging.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * Base provider for a language's documentation. Similar role to ProjectileData: manages parsing, indexing and lookup
 * for a single language.
 */
public abstract class AbstractDocumentationProvider {

    private static final Logger log = Logger.getClientInstance();

    protected final DocumentationIndex index = new DocumentationIndex();
    protected final List<BiConsumer<Integer, Integer>> listeners = new CopyOnWriteArrayList<>();

    /**
     * Index project files (implementation specific).
     */
    public abstract void indexProjectFiles();

    /**
     * Index a list of files. The files get filtered by {@link #acceptsFile(File)} before being passed to
     * {@link #indexFilesInternal(List)}. Entries of files that were indexed before are replaced, those of deleted files
     * removed.
     */
    public void indexFiles(List<File> files) {
        indexFilesInternal(files.stream().filter(this::acceptsFile).toList());
    }

    /**
     * Index a list of files. Internal method which is actually responsible for indexing.
     */
    protected void indexFilesInternal(List<File> files) {
        if (files.isEmpty()) return;
        AtomicInteger processed = new AtomicInteger();
        // A handful of changed files is not worth starting threads for
        Stream<File> stream = files.size() < 8 ? files.stream() : files.parallelStream();
        stream.forEach(file -> {
            List<DocumentationEntry> entries = List.of();
            try {
                if (file.isFile()) entries = indexFile(file);
            } catch (Exception e) {
                log.error("Failed to index the documentation of '%s'.".formatted(file));
                log.error(e);
            }
            index.replace(file, entries);
            notifyLoadingListeners(processed.incrementAndGet(), files.size());
        });
    }

    /**
     * Extracts the documentation entries of a single file.
     */
    protected abstract List<DocumentationEntry> indexFile(File file) throws Exception;

    /**
     * For a given text and absolute offset, extract the name and optional type to search for. Example: for XML it may
     * return name="MyTag", type="tag"; for Lua name="foo", type="function". Return null if no sensible lookup could be
     * derived.
     */
    public abstract DocumentationLookup getLookup(String text, int pos);

    /**
     * Add entries from an external source (XML etc.).
     */
    public void addExternalEntries(List<DocumentationEntry> entries) {
        if (entries == null) return;
        index.addAll(entries);
    }

    /**
     * Find documentation entries by name and optional type, those of the project first.
     */
    public List<DocumentationEntry> find(String name, String type) {
        return index.find(name, type);
    }

    public int getIndexSize() {
        return index.size();
    }

    public abstract boolean acceptsFile(File file);

    /**
     * Documentation of whatever stands at a position of a text, the most fitting entry first.
     *
     * @param file the file the text belongs to, or null. Its own comments win over those of other files.
     */
    public abstract List<DocumentationEntry> describe(String text, int pos, File file);

    /**
     * Suggestions for the word at a position of a text, the most likely first.
     */
    public abstract List<Completion> complete(String text, int pos);

    /**
     * Sorts entries of the given file to the front and leaves the order alone otherwise.
     */
    protected static List<DocumentationEntry> preferFile(List<DocumentationEntry> entries, File file) {
        if (file == null || entries.size() < 2) return entries;
        List<DocumentationEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(e -> !file.equals(e.sourceFile())));
        return sorted;
    }

    public void addLoadingListener(BiConsumer<Integer, Integer> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    protected void notifyLoadingListeners(int current, int total) {
        for (BiConsumer<Integer, Integer> listener : listeners) {
            listener.accept(current, total);
        }
    }
}
