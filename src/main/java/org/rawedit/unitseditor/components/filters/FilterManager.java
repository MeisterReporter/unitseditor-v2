package org.rawedit.unitseditor.components.filters;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;
import javafx.collections.SetChangeListener;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class FilterManager {

    private final List<FileFilter> activeFilters = new ArrayList<>();
    private final BooleanProperty filterActive = new SimpleBooleanProperty(false);
    private final FileExtensionRegistry extensionRegistry = new FileExtensionRegistry();

    // Active extension filters
    private final ObservableSet<String> activeExtensions = FXCollections.observableSet();

    // Current search settings
    private String currentSearchText = "";
    private SearchMode currentSearchMode = SearchMode.CONTAINS;
    private boolean caseSensitive = false;

    private Runnable onFilterChanged;

    public FilterManager() {
        // Listener for extension changes
        activeExtensions.addListener((SetChangeListener.Change<? extends String> change) -> {
            updateExtensionFilter();
            notifyFilterChanged();
        });
    }

    public void setOnFilterChanged(Runnable callback) {
        this.onFilterChanged = callback;
    }

    private void notifyFilterChanged() {
        if (onFilterChanged != null) {
            onFilterChanged.run();
        }
    }

    /**
     * Scans a directory for extensions
     */
    public void scanDirectory(File directory) {
        extensionRegistry.clear();
        extensionRegistry.scanDirectory(directory);
    }

    /**
     * Returns the extension registry
     */
    public FileExtensionRegistry getExtensionRegistry() {
        return extensionRegistry;
    }

    /**
     * Returns active extensions
     */
    public ObservableSet<String> getActiveExtensions() {
        return activeExtensions;
    }

    /**
     * Toggles an extension
     */
    public void toggleExtension(String extension) {
        if (activeExtensions.contains(extension)) {
            activeExtensions.remove(extension);
        } else {
            activeExtensions.add(extension);
        }
    }

    /**
     * Activates/Deactivates an extension
     */
    public void setExtensionActive(String extension, boolean active) {
        if (active) {
            activeExtensions.add(extension);
        } else {
            activeExtensions.remove(extension);
        }
    }

    /**
     * Clears all extension filters
     */
    public void clearExtensionFilters() {
        activeExtensions.clear();
    }

    /**
     * Updates extension filters based on activeExtensions
     */
    private void updateExtensionFilter() {
        // Remove old extension filters
        activeFilters.removeIf(f -> f instanceof ExtensionFilter);

        if (!activeExtensions.isEmpty()) {
            addFilter(new ExtensionFilter(activeExtensions.toArray(new String[0])));
        }

        updateFilterState();
    }

    /**
     * Adds a filter
     */
    public void addFilter(FileFilter filter) {
        activeFilters.add(filter);
        updateFilterState();
    }

    /**
     * Removes all filters
     */
    public void clearFilters() {
        activeFilters.clear();
        activeExtensions.clear();
        currentSearchText = "";
        updateFilterState();
        notifyFilterChanged();
    }

    /**
     * Sets the text search
     */
    public void setTextSearch(String searchText, SearchMode mode, boolean caseSensitive) {
        // Remove old text filters
        activeFilters.removeIf(f -> f instanceof TextSearchFilter);

        this.currentSearchText = searchText;
        this.currentSearchMode = mode;
        this.caseSensitive = caseSensitive;

        if (searchText != null && !searchText.trim().isEmpty()) {
            addFilter(new TextSearchFilter(searchText.trim(), mode, caseSensitive));
        }

        updateFilterState();
        notifyFilterChanged();
    }

    /**
     * Checks whether a file is accepted
     */
    public boolean accepts(File file) {
        if (activeFilters.isEmpty()) return true;

        // All filters must approve (AND logic)
        return activeFilters.stream().allMatch(f -> f.accepts(file));
    }

    /**
     * Indicates whether filters are active
     */
    public boolean isFilterActive() {
        return !activeFilters.isEmpty();
    }

    public BooleanProperty filterActiveProperty() {
        return filterActive;
    }

    private void updateFilterState() {
        filterActive.set(!activeFilters.isEmpty());
    }

    // Getters for UI
    public String getCurrentSearchText() {
        return currentSearchText;
    }

    public SearchMode getCurrentSearchMode() {
        return currentSearchMode;
    }

    public boolean isCaseSensitive() {
        return caseSensitive;
    }
}