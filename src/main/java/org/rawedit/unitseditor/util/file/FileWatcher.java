package org.rawedit.unitseditor.util.file;

import org.jetbrains.annotations.NotNull;
import org.rawedit.logging.Logger;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.nio.file.StandardWatchEventKinds.*;

/**
 * Monitors a file system directory tree for changes using Java NIO {@link WatchService}.
 * <p>
 * This watcher:
 * <ul>
 *   <li>Watches a root directory recursively (if enabled) for file/directory creation, modification, and deletion.</li>
 *   <li>Debounce rapid consecutive events on the same path to reduce listener noise.</li>
 *   <li>Collects changed paths internally, allowing polling via {@link #pollChangedPaths()} or {@link #drainChangedPathKinds()}.</li>
 *   <li>Notifies registered {@link FileChangeListener}s with a complete batch of accumulated changes.</li>
 *   <li>Runs watch polling in a background daemon thread.</li>
 * </ul>
 * <p>
 * Usage example:
 * <pre>
 *   FileWatcher watcher = new FileWatcher(Paths.get("/path/to/watch"), true);
 *   watcher.addListener(changedPaths -&gt; {
 *       changedPaths.forEach((path, kinds) -&gt;
 *           System.out.println(path + ": " + kinds));
 *   });
 *   watcher.start();
 *   // Listener is called whenever debounce delay expires and changes exist
 *   watcher.stop();
 * </pre>
 */
public class FileWatcher implements AutoCloseable {

    private static final Logger log = Logger.getClientInstance();

    private final WatchService watchService;

    private final Map<WatchKey, Path> keys = new ConcurrentHashMap<>();
    private final List<FileChangeListener> listeners = new CopyOnWriteArrayList<>();
    private final Map<Path, ScheduledFuture<?>> debounceMap = new ConcurrentHashMap<>();

    /**
     * Internally collected, debounced changes: path → set of WatchEvent.Kind values. This map accumulates all changes
     * until the next notification fire.
     */
    private final Map<Path, Set<WatchEvent.Kind<?>>> changedPaths = new ConcurrentHashMap<>();

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "file-watcher-scheduler");
        t.setDaemon(true);
        return t;
    });
    private final ExecutorService poller = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "file-watcher-poller");
        t.setDaemon(true);
        return t;
    });

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Path root;
    private final boolean recursive;
    private final Duration debounceDelay;

    /**
     * Creates a new FileWatcher for the given root path.
     *
     * @param root          the root path to watch (must exist)
     * @param recursive     if {@code true}, watches subdirectories recursively
     * @param debounceDelay delay before notifying listeners; {@code null} defaults to 200 ms
     *
     * @throws IOException         if the root path does not exist or WatchService creation fails
     * @throws NoSuchFileException if the root path does not exist
     */
    public FileWatcher(Path root, boolean recursive, Duration debounceDelay) throws IOException {
        this.root = root.toAbsolutePath();
        this.recursive = recursive;
        this.debounceDelay = debounceDelay == null ? Duration.ofMillis(200) : debounceDelay;
        this.watchService = FileSystems.getDefault().newWatchService();
        if (Files.notExists(this.root)) throw new NoSuchFileException(this.root.toString());
        // Register root synchronously
        register(this.root);
        // Register subdirectories asynchronously if recursive
        if (recursive) {
            poller.submit(() -> {
                try {
                    long ms = System.currentTimeMillis();
                    registerAllSubdirectories(this.root);
                    log.info("FileWatcher: Registered subdirectories in "
                            + (System.currentTimeMillis() - ms) + " ms");
                } catch (IOException e) {
                    log.error("Error registering subdirectories.");
                    log.error(e);
                }
            });
        }
    }

    /**
     * Creates a new FileWatcher with default debounce delay of 200 ms.
     *
     * @param root      the root path to watch
     * @param recursive if {@code true}, watches subdirectories recursively
     *
     * @throws IOException if the root path does not exist or WatchService creation fails
     */
    public FileWatcher(Path root, boolean recursive) throws IOException {
        this(root, recursive, Duration.ofMillis(200));
    }

    /**
     * Adds a listener to be notified when file changes are detected (after debouncing).
     * <p>
     * The listener receives a map of all accumulated changes in a single call.
     *
     * @param l the listener; ignored if {@code null}
     */
    public void addListener(FileChangeListener l) {
        if (l != null) listeners.add(l);
    }

    /**
     * Removes a previously added listener.
     *
     * @param l the listener to remove
     */
    public void removeListener(FileChangeListener l) {
        listeners.remove(l);
    }

    /**
     * Starts watching for file changes in a background thread. Safe to call multiple times; subsequent calls are
     * no-ops.
     */
    public void start() {
        if (!running.compareAndSet(false, true)) return;
        poller.submit(this::processEvents);
    }

    /**
     * Stops the watcher and shuts down background threads. Safe to call multiple times; subsequent calls are no-ops.
     */
    public void stop() {
        Thread t = new Thread(() -> {
            if (!running.compareAndSet(true, false)) return;
            try {
                watchService.close();
            } catch (IOException ignored) {
            }
            poller.shutdownNow();
            scheduler.shutdownNow();
        }, "File Watcher Stop Thread");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Registers a directory for watch events.
     *
     * @param dir the directory to register
     *
     * @throws IOException if registration fails
     */
    private void register(Path dir) throws IOException {
        WatchKey key = dir.register(watchService, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY);
        keys.put(key, dir);
    }

    /**
     * Recursively registers all directories in the tree starting from {@code start}.
     *
     * @param start the root directory to begin registration
     *
     * @throws IOException if registration fails
     */
    private void registerAll(final Path start) throws IOException {
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
            @Override
            public @NotNull FileVisitResult preVisitDirectory(@NotNull Path dir,
                                                              @NotNull BasicFileAttributes attrs) throws IOException {
                register(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * Registers all subdirectories (excluding root) recursively. Called asynchronously during initialization.
     *
     * @param start the root directory to begin registration
     *
     * @throws IOException if registration fails
     */
    private void registerAllSubdirectories(final Path start) throws IOException {
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
            @Override
            public @NotNull FileVisitResult preVisitDirectory(@NotNull Path dir,
                                                              @NotNull BasicFileAttributes attrs) throws IOException {
                // Skip root, already registered
                if (!dir.equals(start)) {
                    register(dir);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * Main event processing loop (runs in background thread). Polls watch events, schedules debounced notifications,
     * and updates the {@link #changedPaths} map.
     */
    private void processEvents() {
        while (running.get()) {
            WatchKey key;
            try {
                key = watchService.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (ClosedWatchServiceException e) {
                break;
            }

            Path dir = keys.get(key);
            if (dir == null) {
                key.reset();
                continue;
            }

            for (WatchEvent<?> ev : key.pollEvents()) {
                WatchEvent.Kind<?> kind = ev.kind();

                if (kind == StandardWatchEventKinds.OVERFLOW) {
                    // Overflow - best effort: notify root as modified
                    scheduleDebouncedNotify(root, ENTRY_MODIFY);
                    continue;
                }

                @SuppressWarnings("unchecked")
                WatchEvent<Path> pathEvent = (WatchEvent<Path>) ev;
                Path name = pathEvent.context();
                Path child = dir.resolve(name).toAbsolutePath();

                // If directory created and recursive mode => register new subtree
                if (kind == ENTRY_CREATE) {
                    try {
                        if (recursive && Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                            registerAll(child);
                        }
                    } catch (IOException ignored) {
                    }
                }

                // debounce notifications for the same path
                scheduleDebouncedNotify(child, kind);
            }

            boolean valid = key.reset();
            if (!valid) {
                keys.remove(key);
                if (keys.isEmpty()) break;
            }
        }
    }

    /**
     * Schedules a debounced notification for the given path and event kind. If a notification is already scheduled for
     * this path, it is canceled and rescheduled.
     *
     * @param path the changed path
     * @param kind the type of change (ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE)
     */
    private void scheduleDebouncedNotify(Path path, WatchEvent.Kind<?> kind) {
        // cancel existing scheduled task for this path, schedule new one
        ScheduledFuture<?> prev = debounceMap.get(path);
        if (prev != null && !prev.isDone()) prev.cancel(false);

        ScheduledFuture<?> f = scheduler.schedule(() -> {
            debounceMap.remove(path);
            // record the debounced change
            changedPaths.computeIfAbsent(path, p -> new CopyOnWriteArraySet<>()).add(kind);
            // notify listeners with batch of accumulated changes
            notifyListeners();
        }, debounceDelay.toMillis(), TimeUnit.MILLISECONDS);

        debounceMap.put(path, f);
    }

    /**
     * Notifies all registered listeners with the accumulated batch of changes. Exceptions in listeners are logged but
     * do not stop further notifications. Clears the changes map after notification.
     */
    private void notifyListeners() {
        if (changedPaths.isEmpty()) return;

        Map<Path, Set<WatchEvent.Kind<?>>> snapshot = new HashMap<>(changedPaths);
        changedPaths.clear();

        for (FileChangeListener l : listeners) {
            try {
                l.onChanges(snapshot);
            } catch (Exception e) {
                log.error(e);
            }
        }
    }

    /**
     * Returns a snapshot of collected changed paths without clearing the internal collection.
     * <p>
     * Use this method if you want to inspect changes without consuming them.
     *
     * @return list of paths that have changed since the watcher started (or last clear)
     */
    public List<Path> getChangedPathsSnapshot() {
        return new ArrayList<>(changedPaths.keySet());
    }

    /**
     * Returns and clears the list of collected changed paths.
     * <p>
     * This is useful for periodic polling: retrieves all changes accumulated since the last poll and resets the
     * internal collection.
     *
     * @return list of paths that have changed; empty if no changes were collected
     */
    public List<Path> pollChangedPaths() {
        List<Path> out = new ArrayList<>(changedPaths.keySet());
        changedPaths.clear();
        return out;
    }

    /**
     * Returns and clears the map of changed paths with their associated event kinds.
     * <p>
     * This method provides more granular information than {@link #pollChangedPaths()}. For each path, the set of event
     * kinds (ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE) is included.
     *
     * @return map of paths to their event kind sets; empty if no changes were collected
     */
    public Map<Path, Set<WatchEvent.Kind<?>>> drainChangedPathKinds() {
        Map<Path, Set<WatchEvent.Kind<?>>> out = new HashMap<>(changedPaths);
        changedPaths.clear();
        return out;
    }

    /**
     * Closes the watcher and releases all resources. This is equivalent to calling {@link #stop()}.
     */
    @Override
    public void close() {
        stop();
    }
}
