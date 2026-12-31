package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.jetbrains.annotations.NotNull;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.components.filters.FileExtensionRegistry;
import org.rawedit.unitseditor.components.filters.FilterManager;
import org.rawedit.unitseditor.components.filters.SearchMode;
import org.rawedit.unitseditor.components.filters.TextSearchFilter;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.IOException;
import java.util.Objects;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

public class ProjectExplorer extends VBox {

    private static final Logger log = Logger.getClientInstance();
    private static final int MOST_RESULTS = 1000;

    public static final String PROGRESS_ID = "project-load";

    private final ObjectProperty<File> rootDirectory = new SimpleObjectProperty<>(ProjectExplorer.this, "root");
    private final ObjectProperty<Consumer<File>> onFileSelected = new SimpleObjectProperty<>(ProjectExplorer.this,
            "onFileSelected");
    private final ObjectProperty<Consumer<File>> onFileDoubleClicked = new SimpleObjectProperty<>(ProjectExplorer.this,
            "onFileDoubleClick");
    private final ObjectProperty<EventHandler<ActionEvent>> onCollapseClicked = new SimpleObjectProperty<>(
            ProjectExplorer.this, "onCollapse");

    private final ObjectProperty<Boolean> refreshButton = new SimpleObjectProperty<>(ProjectExplorer.this, "refresh",
            false);
    private final ObjectProperty<Boolean> searchButton = new SimpleObjectProperty<>(ProjectExplorer.this, "search",
            true);
    private final ObjectProperty<Boolean> collapseButton = new SimpleObjectProperty<>(ProjectExplorer.this, "collapse",
            true);
    private final ObjectProperty<Boolean> showSearchBar = new SimpleObjectProperty<>(ProjectExplorer.this, "showSearch",
            false);

    @FXML
    private TreeView<FileTreeItem> treeView;
    @FXML
    private Button refresh;
    @FXML
    private Button search;
    @FXML
    private Button collapse;
    @FXML
    private HBox searchContainer;
    @FXML
    private TextField searchField;
    private CheckMenuItem caseItem;
    private CheckMenuItem regexItem;
    private CheckMenuItem pathItem;
    @FXML
    private MenuButton filterMenuButton;

    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
            Language.getLocale(), ProjectExplorer.class.getClassLoader());

    private FilterManager filterManager;
    /** What was open before the user started to filter. */
    private Set<String> expandedBefore;
    /** Counts the searches, so that the result of an old one is not shown. */
    private int searches;

    private Function<TreeView<FileTreeItem>, ContextMenu> contextMenuSupplier;

    /** Shows a file in the file manager of the system. */
    public static void revealInExplorer(File file) {
        String os = System.getProperty("os.name").toLowerCase();
        String path = file.getAbsolutePath();
        List<String> command = os.contains("win") ? List.of("explorer.exe", "/select,", path)
                : os.contains("mac") ? List.of("open", "-R", path)
                : List.of("xdg-open", file.isDirectory() ? path : file.getAbsoluteFile().getParent());
        try {
            new ProcessBuilder(command).start();
        } catch (IOException e) {
            log.error(e);
        }
    }

    public ProjectExplorer() {
        loadFXML();
        initialize();
    }

    // -------------------------
    // Component Construction --
    // -------------------------

    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/project_explorer.fxml")
        );
        // Root already specified.
        // loader.setRoot(this);
        loader.setResources(texts);
        loader.setController(this);

        try {
            VBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
        } catch (IOException e) {
            throw new RuntimeException("Failed to load ProjectExplorer.fxml", e);
        }
    }

    private void initialize() {
        filterManager = new FilterManager();
        filterManager.setOnFilterChanged(this::refreshTreeWithState);

        treeView.setCellFactory(tv -> new FileTreeCell());

        rootDirectory.addListener((obs, oldVal, newVal) -> {
            if (newVal != null && newVal.exists()) {
                loadDirectory(newVal);
            }
        });
        showSearchBar.addListener((obs, oldVal, newVal) -> {
            searchContainer.setManaged(newVal);
            searchContainer.setVisible(newVal);
            if (newVal) {
                searchField.requestFocus();
            } else if (filterManager.isFilterActive()) {
                // Nobody would know why files are missing
                clearFilters();
            }
        });
        searchContainer.setManaged(showSearchBar.get());
        searchContainer.setVisible(showSearchBar.get());
        refreshButton.addListener((obs, oldVal, newVal) -> {
            refresh.setManaged(newVal);
            refresh.setVisible(newVal);
        });
        refresh.setManaged(refreshButton.get());
        refresh.setVisible(refreshButton.get());
        searchButton.addListener((obs, oldVal, newVal) -> {
            search.setManaged(newVal);
            search.setVisible(newVal);
        });
        search.setManaged(searchButton.get());
        search.setVisible(searchButton.get());
        collapseButton.addListener((obs, oldVal, newVal) -> {
            collapse.setManaged(newVal);
            collapse.setVisible(newVal);
        });
        collapse.setManaged(collapseButton.get());
        collapse.setVisible(collapseButton.get());

        caseItem = searchOption("find.case");
        regexItem = searchOption("project_explorer.regex");
        pathItem = searchOption("project_explorer.path");
        regexItem.selectedProperty().addListener((obs, old, on) -> {
            if (on) pathItem.setSelected(false);
        });
        pathItem.selectedProperty().addListener((obs, old, on) -> {
            if (on) regexItem.setSelected(false);
        });

        treeView.setContextMenu(createContextMenu());
        treeView.addEventFilter(MouseEvent.ANY, event -> {
            if (event.isPopupTrigger()) {
                FileTreeCell pickResult = null;
                if (event.getPickResult().getIntersectedNode() instanceof FileTreeCell) {
                    pickResult = (FileTreeCell) event.getPickResult().getIntersectedNode();
                } else {
                    Node n = event.getPickResult().getIntersectedNode();
                    while (n != null) {
                        if (n instanceof FileTreeCell cell) {
                            pickResult = cell;
                            break;
                        }
                        n = n.getParent();
                    }
                }
                if (pickResult != null) {
                    treeView.getSelectionModel().select(pickResult.getTreeItem());
                    treeView.setContextMenu(createContextMenu());
                }
            }
        });
    }

    private void loadDirectory(File directory) {
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(PROGRESS_ID, texts.getString("project_explorer.loading"));
        notification.setIndeterminate(true);

        Thread loadThread = new Thread(() -> {
            try {
                filterManager.scanDirectory(directory);
                TreeItem<FileTreeItem> root = createTreeItem(directory);

                Platform.runLater(() -> {
                    rebuildFilterMenu();
                    root.setExpanded(true);
                    treeView.setRoot(root);

                    notification.setCompleted(true);
                    ProgressNotificationManager.getInstance().removeNotification(PROGRESS_ID);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    log.error(e);
                    notification.setCompleted(true);
                    ProgressNotificationManager.getInstance().removeNotification(PROGRESS_ID);
                });
            }
        });

        loadThread.setDaemon(true);
        loadThread.start();
    }


    /**
     * Create a tree item recursively for the given file/folder.
     */
    private TreeItem<FileTreeItem> createTreeItem(File file) {
        FileTreeItem item = new FileTreeItem(file);
        TreeItem<FileTreeItem> treeItem = new TreeItem<>(item);

        if (file.isDirectory()) {
            treeItem.expandedProperty().addListener((obs, wasExpanded, isExpanded) -> {
                if (isExpanded) {
                    if (treeItem.getChildren().size() == 1
                            && treeItem.getChildren().getFirst().getValue().file() == null) {
                        loadChildren(treeItem, file);
                    }
                }
            });

            // Placeholder for displaying expand icon
            treeItem.getChildren().add(new TreeItem<>(new FileTreeItem(null)));
        }

        return treeItem;
    }

    /**
     * Load children of a directory into the given tree item.
     */
    private void loadChildren(TreeItem<FileTreeItem> parentItem, File directory) {
        parentItem.getChildren().setAll(list(directory).stream().map(this::createTreeItem).toList());
    }

    // ---------------
    // Context Menu --
    // ---------------

    private ContextMenu createContextMenu() {
        if (contextMenuSupplier != null) {
            return contextMenuSupplier.apply(treeView);
        }
        ContextMenu menu = new ContextMenu();

        MenuItem openItem = new MenuItem(texts.getString("project_explorer.open"));
        openItem.setOnAction(e -> {
            TreeItem<FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
            if (selected != null && onFileDoubleClicked.get() != null) {
                onFileDoubleClicked.get().accept(selected.getValue().file());
            }
        });

        MenuItem revealItem = new MenuItem(texts.getString("project_explorer.reveal"));
        revealItem.setOnAction(e -> {
            TreeItem<FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                revealInExplorer(selected.getValue().file());
            }
        });

        menu.getItems().addAll(openItem, revealItem);
        return menu;
    }

    private CheckMenuItem searchOption(String key) {
        CheckMenuItem item = new CheckMenuItem(texts.getString(key));
        item.selectedProperty().addListener((obs, old, on) -> onSearchChanged());
        return item;
    }

    private void rebuildFilterMenu() {
        filterMenuButton.getItems().setAll(caseItem, regexItem, pathItem, new SeparatorMenuItem());

        FileExtensionRegistry registry = filterManager.getExtensionRegistry();

        // Create a CheckMenuItem for each extension
        for (String extension : registry.getExtensions()) {
            int count = registry.getCount(extension);
            String displayName = FileExtensionRegistry.getExtensionWithoutDot(extension)
                    + " (" + count + ")";

            CheckMenuItem item = new CheckMenuItem(displayName);
            item.setUserData(extension); // Store extension

            // Listener
            item.selectedProperty().addListener((obs, old, selected) -> {
                filterManager.setExtensionActive(extension, selected);
            });

            filterMenuButton.getItems().add(item);
        }

        // Separator
        if (!registry.getExtensions().isEmpty()) {
            filterMenuButton.getItems().add(new SeparatorMenuItem());
        }

        // Clear All
        MenuItem clearAll = new MenuItem(texts.getString("project_explorer.clear"));
        clearAll.setOnAction(e -> clearFilters());

        filterMenuButton.getItems().add(clearAll);
    }

    private void clearFilters() {
        searchField.clear();
        filterMenuButton.getItems().stream()
                .filter(item -> item instanceof CheckMenuItem)
                .map(item -> (CheckMenuItem) item)
                .forEach(item -> item.setSelected(false));
        filterManager.clearFilters();
    }

    /**
     * Shows all files again, or with a filter only those that fit, in whatever folder they are.
     */
    private void refreshTreeWithState() {
        TreeItem<FileTreeItem> root = treeView.getRoot();
        if (root == null) return;
        File folder = root.getValue().file();
        int search = ++searches;
        if (!filterManager.isFilterActive()) {
            if (expandedBefore == null) return;
            TreeItem<FileTreeItem> all = createTreeItem(folder);
            all.setExpanded(true);
            restoreExpandedPaths(all, expandedBefore);
            expandedBefore = null;
            TreeItem<FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
            treeView.setRoot(all);
            if (selected != null && selected.getValue().file() != null) reveal(selected.getValue().file());
            return;
        }
        if (expandedBefore == null) {
            expandedBefore = new HashSet<>();
            collectExpandedPaths(root, expandedBefore);
        }
        Thread thread = new Thread(() -> {
            TreeItem<FileTreeItem> found = createFilteredItem(folder, new int[]{MOST_RESULTS});
            Platform.runLater(() -> {
                if (search == searches) {
                    treeView.setRoot(found != null ? found : new TreeItem<>(new FileTreeItem(folder)));
                }
            });
        }, "Filter project");
        thread.setDaemon(true);
        thread.start();
    }

    /** A folder with only the files that fit, or null if there are none. */
    private TreeItem<FileTreeItem> createFilteredItem(File folder, int[] left) {
        TreeItem<FileTreeItem> item = new TreeItem<>(new FileTreeItem(folder));
        for (File file : list(folder)) {
            if (left[0] <= 0) break;
            if (file.isDirectory()) {
                TreeItem<FileTreeItem> child = createFilteredItem(file, left);
                if (child != null) item.getChildren().add(child);
            } else if (filterManager.accepts(file)) {
                left[0]--;
                item.getChildren().add(new TreeItem<>(new FileTreeItem(file)));
            }
        }
        item.setExpanded(true);
        return item.getChildren().isEmpty() ? null : item;
    }

    /** What a folder shows, folders first. */
    private static List<File> list(File folder) {
        File[] files = folder.listFiles(file -> !file.isHidden());
        if (files == null) return List.of();
        return Stream.of(files).sorted(Comparator.comparing(File::isFile)
                .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /**
     * Shows files that were added and removes those that are gone. Everything else stays as it is.
     */
    public void filesChanged(List<File> files) {
        if (treeView.getRoot() == null || expandedBefore != null) return;
        files.stream().map(File::getParentFile).filter(Objects::nonNull).distinct().forEach(folder -> {
            // A new folder is reported by its files: update the first folder above that is shown
            for (File f = folder; f != null; f = f.getParentFile()) {
                TreeItem<FileTreeItem> item = find(treeView.getRoot(), f);
                if (item == null) continue;
                if (!isUnloaded(item)) update(item);
                return;
            }
        });
    }

    private static boolean isUnloaded(TreeItem<FileTreeItem> item) {
        return item.getChildren().size() == 1 && item.getChildren().getFirst().getValue().file() == null;
    }

    private void update(TreeItem<FileTreeItem> item) {
        List<File> now = list(item.getValue().file());
        item.getChildren().removeIf(child -> !now.contains(child.getValue().file()));
        for (int i = 0; i < now.size(); i++) {
            if (i < item.getChildren().size() && item.getChildren().get(i).getValue().file().equals(now.get(i))) continue;
            item.getChildren().add(i, createTreeItem(now.get(i)));
        }
    }

    private static TreeItem<FileTreeItem> find(TreeItem<FileTreeItem> item, File file) {
        File own = item.getValue().file();
        if (own == null) return null;
        if (own.equals(file)) return item;
        if (!file.toPath().startsWith(own.toPath())) return null;
        for (TreeItem<FileTreeItem> child : item.getChildren()) {
            TreeItem<FileTreeItem> found = find(child, file);
            if (found != null) return found;
        }
        return null;
    }

    /** Opens the folders above a file and selects it. */
    public void reveal(File file) {
        TreeItem<FileTreeItem> root = treeView.getRoot();
        if (root == null || !file.toPath().startsWith(root.getValue().file().toPath())) return;
        TreeItem<FileTreeItem> item = root;
        while (item != null && !item.getValue().file().equals(file)) {
            item.setExpanded(true);
            TreeItem<FileTreeItem> next = null;
            for (TreeItem<FileTreeItem> child : item.getChildren()) {
                File own = child.getValue().file();
                if (own != null && file.toPath().startsWith(own.toPath())) next = child;
            }
            item = next;
        }
        if (item == null) return;
        treeView.getSelectionModel().select(item);
        treeView.scrollTo(Math.max(0, treeView.getRow(item) - 5));
    }

    /**
     * Collects all expanded paths
     */
    private void collectExpandedPaths(TreeItem<FileTreeItem> item, Set<String> expandedPaths) {
        if (item.getValue() != null && item.getValue().file() != null) {
            if (item.isExpanded()) {
                expandedPaths.add(item.getValue().file().getAbsolutePath());
            }
        }

        for (TreeItem<FileTreeItem> child : item.getChildren()) {
            collectExpandedPaths(child, expandedPaths);
        }
    }

    /**
     * Restores expanded paths
     */
    private void restoreExpandedPaths(TreeItem<FileTreeItem> item, Set<String> expandedPaths) {
        if (item.getValue() != null && item.getValue().file() != null) {
            String path = item.getValue().file().getAbsolutePath();

            if (expandedPaths.contains(path)) {
                item.setExpanded(true);

                // Load children if necessary
                if (item.getChildren().size() == 1
                        && item.getChildren().getFirst().getValue().file() == null) {
                    loadChildren(item, item.getValue().file());
                }

                // Recurse for children
                for (TreeItem<FileTreeItem> child : item.getChildren()) {
                    restoreExpandedPaths(child, expandedPaths);
                }
            }
        }
    }

    // ---------------
    // FXML Actions --
    // ---------------

    @FXML
    private void onSearch() {
        showSearchBar.setValue(!showSearchBar.get());
    }

    @FXML
    private void onRefresh() {
        File root = rootDirectory.get();
        if (root != null) {
            loadDirectory(root);
        }
    }

    @FXML
    private void onCollapse() {
        if (onCollapseClicked.get() != null)
            onCollapseClicked.get().handle(null);
    }

    @FXML
    private void onSearchChanged() {
        String query = searchField.getText();
        SearchMode mode = regexItem.isSelected() ? SearchMode.REGEX
                : pathItem.isSelected() ? SearchMode.PATH : SearchMode.CONTAINS;
        boolean caseSensitive = caseItem.isSelected();

        // Validation for regex
        if (mode == SearchMode.REGEX && !query.isEmpty()) {
            if (!TextSearchFilter.isValidRegex(query)) {
                searchField.setStyle("-fx-border-color: -color-error;");
                return;
            }
        }
        searchField.setStyle("");

        filterManager.setTextSearch(query, mode, caseSensitive);
    }

    @FXML
    private void onTreeItemClicked(MouseEvent event) {
        TreeItem<FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
        if (selected == null || selected.getValue().file() == null) return;

        File file = selected.getValue().file();

        // Single Click
        if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 1) {
            if (onFileSelected.get() != null) {
                onFileSelected.get().accept(file);
            }
        }

        // Double Click
        if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
            if (onFileDoubleClicked.get() != null) {
                onFileDoubleClicked.get().accept(file);
            }
        }
    }

    // -------------
    // Data Model --
    // -------------

    public record FileTreeItem(File file) {

        public String getDisplayName() {
            return file != null ? file.getName() : "";
        }

        @Override
        public @NotNull String toString() {
            return getDisplayName();
        }
    }

    private static class FileTreeCell extends TreeCell<FileTreeItem> {
        @Override
        protected void updateItem(FileTreeItem item, boolean empty) {
            super.updateItem(item, empty);

            if (empty || item == null || item.file() == null) {
                setText(null);
                setGraphic(null);
                getStyleClass().removeAll("directory-cell", "file-cell");
            } else {
                setText(item.getDisplayName());

                File file = item.file();

                // Style classes for CSS
                getStyleClass().removeAll("directory-cell", "file-cell");
                if (file.isDirectory()) {
                    getStyleClass().add("directory-cell");
                    boolean isExpanded = getTreeItem() != null && getTreeItem().isExpanded();
                    String iconName = isExpanded ? IconManager.FOLDER_OPEN : IconManager.FOLDER;
                    setGraphic(IconManager.createIconView(iconName));
                } else {
                    getStyleClass().add("file-cell");
                    String iconName = IconManager.getIconForFile(item.getDisplayName());
                    setGraphic(IconManager.createIconView(iconName));
                }
            }
        }
    }


    // ------------------
    // Getter & Setter --
    // ------------------

    public File getRootDirectory() {
        return rootDirectory.get();
    }

    public void setRootDirectory(File directory) {
        this.rootDirectory.set(directory);
    }

    public ObjectProperty<File> rootDirectoryProperty() {
        return rootDirectory;
    }

    public Consumer<File> getOnFileSelected() {
        return onFileSelected.get();
    }

    public void setOnFileSelected(Consumer<File> handler) {
        this.onFileSelected.set(handler);
    }

    public Consumer<File> getOnFileDoubleClicked() {
        return onFileDoubleClicked.get();
    }

    public void setOnFileDoubleClicked(Consumer<File> handler) {
        this.onFileDoubleClicked.set(handler);
    }

    public EventHandler<ActionEvent> getOnCollapseClicked() {
        return onCollapseClicked.get();
    }

    public void setOnCollapseClicked(EventHandler<ActionEvent> handler) {
        this.onCollapseClicked.set(handler);
    }

    public ObjectProperty<EventHandler<ActionEvent>> onCollapseClickedProperty() {
        return onCollapseClicked;
    }

    public Boolean getRefreshButton() {
        return refreshButton.get();
    }

    public void setRefreshButton(Boolean value) {
        this.refreshButton.set(value);
    }

    public ObjectProperty<Boolean> refreshButtonProperty() {
        return refreshButton;
    }

    public Boolean getSearchButton() {
        return searchButton.get();
    }

    public void setSearchButton(Boolean value) {
        this.searchButton.set(value);
    }

    public ObjectProperty<Boolean> searchButtonProperty() {
        return searchButton;
    }

    public Boolean getCollapseButton() {
        return collapseButton.get();
    }

    public void setCollapseButton(Boolean value) {
        this.collapseButton.set(value);
    }

    public ObjectProperty<Boolean> collapseButtonProperty() {
        return collapseButton;
    }

    public Boolean getShowSearchBar() {
        return showSearchBar.get();
    }

    public void setShowSearchBar(Boolean value) {
        this.showSearchBar.set(value);
    }

    public ObjectProperty<Boolean> showSearchBarProperty() {
        return showSearchBar;
    }

    public Function<TreeView<FileTreeItem>, ContextMenu> getContextMenuSupplier() {
        return contextMenuSupplier;
    }

    public void setContextMenuSupplier(Function<TreeView<FileTreeItem>, ContextMenu> contextMenuSupplier) {
        this.contextMenuSupplier = contextMenuSupplier;
    }
}
