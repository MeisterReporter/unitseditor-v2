package org.rawedit.unitseditor.util.file;

import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.util.Map;
import java.util.Set;

/**
 * Listener interface for file system change notifications.
 * <p>
 * The listener receives a map of all accumulated changes since the last notification,
 * keyed by file path with their associated event kinds.
 */
public interface FileChangeListener {
    /**
     * Called when debounced file changes are detected.
     * <p>
     * This method is invoked after the debounce delay expires, providing a batch
     * of all changes accumulated during that interval.
     *
     * @param changedPaths a map of changed paths to their event kinds.
     *                     Key: absolute file path
     *                     Value: set of event kinds (ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE)
     *                     Empty map if no changes were detected.
     */
    void onChanges(Map<Path, Set<WatchEvent.Kind<?>>> changedPaths);
}
