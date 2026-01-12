package org.rawedit.unitseditor.docs.core;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * Base provider for a language's documentation. Similar role to ProjectileData: manages parsing,
 * indexing and lookup for a single language.
 */
public abstract class AbstractDocumentationProvider {

    protected static final int THREAD_POOL_SIZE = Math.max(2, Runtime.getRuntime().availableProcessors() - 1);

    protected final DocumentationIndex index = new DocumentationIndex();
    protected final List<BiConsumer<Integer, Integer>> listeners = new ArrayList<>();

    /**
     * Index project files (implementation specific).
     */
    public abstract void indexProjectFiles();

    /**
     * Index a list of files. The files get filtered by {@link #acceptsFile(File)} before being passed to
     * {@link #indexFilesInternal(List)}.
     */
    public void indexFiles(List<File> files) {
        indexFilesInternal(files.stream().filter(this::acceptsFile).toList());
    }

    /**
     * Index a list of files. Internal method which is actually responsible for indexing.
     */
    protected void indexFilesInternal(List<File> files) {
        try (ExecutorService executor = Executors.newFixedThreadPool(THREAD_POOL_SIZE)) {
            List<DocumentationEntry> allEntries = new ArrayList<>();
            Object entriesLock = new Object();

            int totalFiles = files.size();
            int[] processedCount = {0};

            for (File file : files) {
                executor.submit(() -> {
                    try {
                        List<DocumentationEntry> fileEntries = indexFile(file);
                        synchronized (entriesLock) {
                            allEntries.addAll(fileEntries);
                            processedCount[0]++;
                            notifyLoadingListeners(processedCount[0], totalFiles);
                        }
                    } catch (Exception ex) {
                        // log or ignore file
                    }
                });
            }

            // Wait for all tasks to complete
            executor.shutdown();
            try {
                if (!executor.awaitTermination(5, TimeUnit.MINUTES)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                executor.shutdownNow();
            }

            // Add all collected entries to index
            allEntries.forEach(index::add);
        }
    }

    /**
     * Indexes a single XML file using regex-based parsing.
     * More efficient than character-by-character scanning.
     */
    protected abstract List<DocumentationEntry> indexFile(File file) throws Exception;

    /**
     * For a given text and absolute offset, extract the name and optional type to search for.
     * Example: for XML it may return name="MyTag", type="tag"; for Lua name="foo", type="function".
     * Return null if no sensible lookup could be derived.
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
     * Find documentation entries by name and optional type.
     * <p>
     * If you want to check case insensitively, convert the name to lower case before calling this.
     */
    public List<DocumentationEntry> find(String name, String type) {
        return index.find(name, type);
    }

    public int getIndexSize() {
        return index.size();
    }

    public abstract boolean acceptsFile(File file);

    /**
     * Add documentation source file to index.
     *
     * @param docSource source file
     */
    public void addSource(File docSource) {
        DocumentationSource source = new DocumentationSource(docSource);
        index.addAll(source.loadEntries());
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
