package org.rawedit.unitseditor.docs.core;

import org.rawedit.logging.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory index of documentation entries for one language.
 */
public final class DocumentationIndex {

    private static final Logger log = Logger.getClientInstance();

    private final Map<IndexKey, List<DocumentationEntry>> index = new HashMap<>();

    private boolean initializing = false;

    /**
     * Add a documentation entry to the index.
     * <p>
     * It is important that the entry is unique. If an entry with the same key already exists, it will be overwritten.
     *
     * @param entry the documentation entry to add
     */
    public void add(DocumentationEntry entry) {
        //
        /*if (initializing && index.containsKey(IndexKey.of(entry))) {
            log.error("Duplicate documentation entry for '%s' of type '%s' at '%s:%d'. Skipping new entry."
                    .formatted(entry.name(), entry.type(), entry.sourceFile(), entry.line()));
            return;
        }*/
        index.computeIfAbsent(IndexKey.of(entry), k -> new ArrayList<>()).add(entry);
    }

    public void addAll(List<DocumentationEntry> entries) {
        for (DocumentationEntry entry : entries) {
            add(entry);
        }
    }

    public List<DocumentationEntry> find(String name, String type) {
        if (initializing) {
            throw new IllegalStateException(
                    "Cannot perform lookup while index is incomplete. Mark index as complete using #endInit()."
            );
        }
        return index.getOrDefault(new IndexKey(name, type), new ArrayList<>());
    }

    public void remove(DocumentationEntry entry) {
        index.remove(IndexKey.of(entry));
    }

    public void clear() {
        index.clear();
    }

    /**
     * Marks the index as initializing.
     * That means data is not yet complete and validation occurs while filling the index.
     */
    public void init() {
        clear();
        initializing = true;
    }

    /**
     * Marks the index as done initializing.
     */
    public void endInit() {
        initializing = false;
    }

    public int size() {
        return index.size();
    }

    public Collection<DocumentationEntry> all() {
        ArrayList<DocumentationEntry> allEntries = new ArrayList<>();
        for (List<DocumentationEntry> entries : index.values()) {
            allEntries.addAll(entries);
        }
        return allEntries;
    }

    private record IndexKey(String name, String type) {
        public static IndexKey of(DocumentationEntry entry) {
            return new IndexKey(entry.name(), entry.type());
        }
    }
}

