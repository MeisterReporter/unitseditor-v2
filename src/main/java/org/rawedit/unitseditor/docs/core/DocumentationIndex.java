package org.rawedit.unitseditor.docs.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * In-memory index of documentation entries for one language. Safe to use from several threads: the editors look up
 * entries while the files are still being indexed or are indexed again after a change.
 */
public final class DocumentationIndex {

    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    private final Map<IndexKey, List<DocumentationEntry>> index = new HashMap<>();
    /**
     * Keys of the entries of each file, to replace them when the file changes.
     */
    private final Map<File, List<IndexKey>> files = new HashMap<>();
    private int size = 0;

    public void add(DocumentationEntry entry) {
        addAll(List.of(entry));
    }

    public void addAll(Collection<DocumentationEntry> entries) {
        lock.writeLock().lock();
        try {
            entries.forEach(this::put);
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Replaces all entries that came from a file.
     */
    public void replace(File file, Collection<DocumentationEntry> entries) {
        lock.writeLock().lock();
        try {
            List<IndexKey> keys = files.remove(file);
            if (keys != null) {
                for (IndexKey key : keys) {
                    List<DocumentationEntry> list = index.get(key);
                    if (list == null) continue;
                    int before = list.size();
                    list.removeIf(e -> file.equals(e.sourceFile()));
                    size -= before - list.size();
                    if (list.isEmpty()) index.remove(key);
                }
            }
            entries.forEach(this::put);
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void put(DocumentationEntry entry) {
        IndexKey key = IndexKey.of(entry);
        index.computeIfAbsent(key, k -> new ArrayList<>(1)).add(entry);
        if (entry.sourceFile() != null) files.computeIfAbsent(entry.sourceFile(), k -> new ArrayList<>()).add(key);
        size++;
    }

    /**
     * Finds the entries of a name. Entries that are not case-sensitive are found with any case.
     */
    public List<DocumentationEntry> find(String name, String type) {
        if (name == null) return List.of();
        lock.readLock().lock();
        try {
            List<DocumentationEntry> result = new ArrayList<>(
                    index.getOrDefault(new IndexKey(name, type), List.of()));
            String lower = name.toLowerCase();
            if (!lower.equals(name)) {
                for (DocumentationEntry entry : index.getOrDefault(new IndexKey(lower, type), List.of())) {
                    if (!entry.caseSensitive()) result.add(entry);
                }
            }
            return result;
        } finally {
            lock.readLock().unlock();
        }
    }

    public void remove(DocumentationEntry entry) {
        lock.writeLock().lock();
        try {
            List<DocumentationEntry> list = index.get(IndexKey.of(entry));
            if (list != null && list.remove(entry)) {
                size--;
                if (list.isEmpty()) index.remove(IndexKey.of(entry));
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void clear() {
        lock.writeLock().lock();
        try {
            index.clear();
            files.clear();
            size = 0;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Number of entries.
     */
    public int size() {
        lock.readLock().lock();
        try {
            return size;
        } finally {
            lock.readLock().unlock();
        }
    }

    public Collection<DocumentationEntry> all() {
        lock.readLock().lock();
        try {
            ArrayList<DocumentationEntry> allEntries = new ArrayList<>(size);
            index.values().forEach(allEntries::addAll);
            return allEntries;
        } finally {
            lock.readLock().unlock();
        }
    }

    private record IndexKey(String name, String type) {
        public static IndexKey of(DocumentationEntry entry) {
            return new IndexKey(entry.caseSensitive() ? entry.name() : entry.name().toLowerCase(), entry.type());
        }
    }
}
