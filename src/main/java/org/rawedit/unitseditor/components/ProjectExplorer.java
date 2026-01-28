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
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

public class ProjectExplorer extends VBox {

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
    @FXML
    private ComboBox<SearchMode> searchModeCombo;
    @FXML
    private CheckBox caseSensitiveCheck;
    @FXML
    private MenuButton filterMenuButton;

    private FilterManager filterManager;

    private Function<TreeView<FileTreeItem>, ContextMenu> contextMenuSupplier;

    public static void revealInExplorer(File file) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            ProcessBuilder pb;
            if (os.contains("win")) {
                pb = new ProcessBuilder("explorer.exe", "/select,'%s'".formatted(file.getAbsolutePath()));
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("open", "-R", "'%s'".formatted(file.getAbsolutePath()));
            } else {
                pb = new ProcessBuilder("xdg-open", "'%s'".formatted(file.getParentFile().getAbsolutePath()));
            }
            pb.start();
        } catch (IOException e) {
            e.printStackTrace();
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
        loader.setResources(ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader()));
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

        searchModeCombo.getItems().addAll(SearchMode.values());
        searchModeCombo.setValue(SearchMode.CONTAINS);
        searchModeCombo.valueProperty().addListener((obs, old, newVal) -> onSearchChanged());

        caseSensitiveCheck.selectedProperty().addListener((obs, old, newVal) -> onSearchChanged());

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
                .createNotification(PROGRESS_ID, "Loading Project...");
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
                    notification.setMessage("Error: " + e.getMessage());
                    notification.setCompleted(true);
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
        parentItem.getChildren().clear();

        File[] files = directory.listFiles();
        if (files == null) return;

        Stream.of(files)
                .filter(file -> !file.isHidden())
                .filter(filterManager::accepts)
                .sorted((f1, f2) -> {
                    if (f1.isDirectory() && !f2.isDirectory()) return -1;
                    if (!f1.isDirectory() && f2.isDirectory()) return 1;
                    return f1.getName().compareToIgnoreCase(f2.getName());
                })
                .forEach(file -> {
                    if (!file.isHidden()) {
                        parentItem.getChildren().add(createTreeItem(file));
                    }
                });
    }

    // ---------------
    // Context Menu --
    // ---------------

    private ContextMenu createContextMenu() {
        if (contextMenuSupplier != null) {
            return contextMenuSupplier.apply(treeView);
        }
        ContextMenu menu = new ContextMenu();

        MenuItem openItem = new MenuItem("Open");
        openItem.setOnAction(e -> {
            TreeItem<FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
            if (selected != null && onFileDoubleClicked.get() != null) {
                onFileDoubleClicked.get().accept(selected.getValue().file());
            }
        });

        MenuItem revealItem = new MenuItem("Reveal in Explorer");
        revealItem.setOnAction(e -> {
            TreeItem<FileTreeItem> selected = treeView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                revealInExplorer(selected.getValue().file());
            }
        });

        menu.getItems().addAll(openItem, revealItem);
        return menu;

    }

    private void rebuildFilterMenu() {
        filterMenuButton.getItems().clear();

        FileExtensionRegistry registry = filterManager.getExtensionRegistry();

        // Create a CheckMenuItem for each extension
        for (String extension : registry.getExtensions()) {
            int count = registry.getCount(extension);
            String displayName = FileExtensionRegistry.getExtensionWithoutDot(extension)
                    + " Files (" + count + ")";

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
        MenuItem clearAll = new MenuItem("Clear All Filters");
        clearAll.setOnAction(e -> {
            filterManager.clearFilters();
            searchField.clear();

            // Deselect all CheckMenuItems
            filterMenuButton.getItems().stream()
                    .filter(item -> item instanceof CheckMenuItem)
                    .map(item -> (CheckMenuItem) item)
                    .forEach(item -> item.setSelected(false));
        });

        filterMenuButton.getItems().add(clearAll);
    }

    private void refreshTreeWithState() {
        TreeItem<FileTreeItem> root = treeView.getRoot();
        if (root == null) return;

        // Save expanded state
        Set<String> expandedPaths = new HashSet<>();
        collectExpandedPaths(root, expandedPaths);

        // Save selection
        TreeItem<FileTreeItem> selectedItem = treeView.getSelectionModel().getSelectedItem();
        String selectedPath = selectedItem != null && selectedItem.getValue().file() != null
                ? selectedItem.getValue().file().getAbsolutePath()
                : null;

        // Rebuild tree
        File rootFile = root.getValue().file();
        TreeItem<FileTreeItem> newRoot = createTreeItem(rootFile);

        // Restore expanded state
        restoreExpandedPaths(newRoot, expandedPaths);

        treeView.setRoot(newRoot);

        // Restore selection
        if (selectedPath != null) {
            restoreSelection(newRoot, selectedPath);
        }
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

    /**
     * Restores selection
     */
    private void restoreSelection(TreeItem<FileTreeItem> item, String selectedPath) {
        if (item.getValue() != null && item.getValue().file() != null) {
            if (item.getValue().file().getAbsolutePath().equals(selectedPath)) {
                treeView.getSelectionModel().select(item);

                // Scroll to item
                int index = treeView.getRow(item);
                treeView.scrollTo(index);
                return;
            }
        }

        for (TreeItem<FileTreeItem> child : item.getChildren()) {
            restoreSelection(child, selectedPath);
        }
    }

    private void applyFilterToTree() {
        TreeItem<FileTreeItem> root = treeView.getRoot();
        if (root != null) {
            applyFilterToNode(root);
        }
    }

    private boolean applyFilterToNode(TreeItem<FileTreeItem> node) {
        if (node.getValue() == null || node.getValue().file() == null) {
            return false;
        }

        File file = node.getValue().file();

        if (file.isDirectory()) {
            // For directories: check children recursively
            boolean hasVisibleChildren = false;

            // First load children if not yet loaded
            if (node.isExpanded() && node.getChildren().size() == 1
                    && node.getChildren().getFirst().getValue().file() == null) {
                loadChildren(node, file);
            }

            // Then apply filter to children
            for (TreeItem<FileTreeItem> child : new ArrayList<>(node.getChildren())) {
                boolean childVisible = applyFilterToNode(child);
                if (childVisible) {
                    hasVisibleChildren = true;
                }
            }

            // Directory is visible if it has visible children
            return hasVisibleChildren;
        } else {
            // For files: check filters
            boolean accepts = filterManager.accepts(file);

            // Hide/Show the TreeItem
            TreeItem<FileTreeItem> parent = node.getParent();
            if (parent != null) {
                if (!accepts && parent.getChildren().contains(node)) {
                    parent.getChildren().remove(node);
                } else if (accepts && !parent.getChildren().contains(node)) {
                    // Re-add it (in correct sorted position)
                    insertSorted(parent, node);
                }
            }

            return accepts;
        }
    }

    private void insertSorted(TreeItem<FileTreeItem> parent, TreeItem<FileTreeItem> child) {
        List<TreeItem<FileTreeItem>> children = parent.getChildren();
        File childFile = child.getValue().file();

        int insertIndex = 0;
        for (TreeItem<FileTreeItem> existing : children) {
            File existingFile = existing.getValue().file();

            // Directories before files
            if (childFile.isDirectory() && !existingFile.isDirectory()) {
                break;
            }
            if (!childFile.isDirectory() && existingFile.isDirectory()) {
                insertIndex++;
                continue;
            }

            // Alphabetical
            if (childFile.getName().compareToIgnoreCase(existingFile.getName()) < 0) {
                break;
            }

            insertIndex++;
        }

        children.add(insertIndex, child);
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
        SearchMode mode = searchModeCombo.getValue();
        boolean caseSensitive = caseSensitiveCheck.isSelected();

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
