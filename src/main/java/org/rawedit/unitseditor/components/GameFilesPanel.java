package org.rawedit.unitseditor.components;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.TreeSet;
import javafx.scene.control.TreeItem;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.collections.ObservableList;
import javafx.util.StringConverter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Everything the game loads, also from archives: to find an original, look at it and copy it into the mod. Without a
 * search it shows the folders. Each path is listed once, with the version that wins.
 */
public final class GameFilesPanel extends VBox {

    private static final int RESULTS = 2000;

    /** Which files are shown. */
    private enum Origin {
        ALL, GAME, MOD, OVERRIDES;

        boolean fits(ResourceLocation location, ResourceIndex resources) {
            boolean own = location.tier().editable();
            return switch (this) {
                case ALL -> true;
                case GAME -> !own;
                case MOD -> own;
                case OVERRIDES -> own && isOverride(location, resources);
            };
        }
    }

    /** A folder with the files in it, or a file. */
    private record Entry(String name, ResourceLocation location, int files) {
        @Override
        public String toString() {
            return name;
        }
    }

    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
            Language.getLocale(), GameFilesPanel.class.getClassLoader());
    private final TextField query = new TextField();
    private final ComboBox<String> type = new ComboBox<>();
    private final ComboBox<Origin> origin = new ComboBox<>();
    private final TreeView<Entry> tree = new TreeView<>();
    private final Label count = new Label();
    private final Button open = new Button();
    private final Button copy = new Button();
    private final Set<String> expanded = new HashSet<>(Set.of("data"));
    private int searches;

    public GameFilesPanel() {
        getStyleClass().addAll("docs-panel", "game-files");
        setMinWidth(250);
        setPrefWidth(340);
        Label title = new Label(texts.getString("game_files.title"));
        title.getStyleClass().add("settings-label");
        Label hint = new Label(texts.getString("game_files.hint"));
        hint.getStyleClass().add("settings-hint");
        hint.setWrapText(true);
        hint.setMinHeight(USE_PREF_SIZE);
        query.setPromptText(texts.getString("game_files.search"));
        String all = texts.getString("game_files.all_types");
        type.getItems().add(all);
        type.setValue(all);
        type.setMinWidth(125);
        type.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(type, Priority.ALWAYS);
        origin.getItems().addAll(Origin.values());
        origin.setValue(Origin.ALL);
        origin.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(origin, Priority.ALWAYS);
        origin.setConverter(new StringConverter<>() {
            @Override
            public String toString(Origin value) {
                return value == null ? "" : texts.getString("game_files.origin." + value.name().toLowerCase(Locale.ROOT));
            }

            @Override
            public Origin fromString(String text) {
                return null;
            }
        });
        count.getStyleClass().add("settings-hint");
        tree.setShowRoot(false);
        tree.setCellFactory(view -> new Cell());
        VBox.setVgrow(tree, Priority.ALWAYS);
        open.setText(texts.getString("game_files.open"));
        open.setOnAction(e -> open(selected()));
        copy.setText(texts.getString("game_files.copy"));
        copy.setOnAction(e -> copy(selected()));
        for (Button button : List.of(open, copy)) button.setMinWidth(USE_PREF_SIZE);
        getChildren().addAll(title, hint, query, new HBox(8, origin, type), tree, new HBox(8, copy, open), count);

        PauseTransition delay = new PauseTransition(Duration.millis(150));
        delay.setOnFinished(e -> search());
        query.textProperty().addListener((obs, old, value) -> delay.playFromStart());
        type.valueProperty().addListener((obs, old, value) -> search());
        origin.valueProperty().addListener((obs, old, value) -> search());
        type.setOnShowing(e -> updateTypes(all));
        query.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) tree.requestFocus();
        });
        tree.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) open(selected());
        });
        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> showActions());
        MenuItem openItem = new MenuItem(open.getText()), copyItem = new MenuItem(copy.getText());
        openItem.setOnAction(e -> open(selected()));
        openItem.disableProperty().bind(open.disableProperty());
        copyItem.setOnAction(e -> copy(selected()));
        copyItem.disableProperty().bind(copy.disableProperty());
        tree.setContextMenu(new ContextMenu(openItem, copyItem));
        showActions();
        search();
    }

    private ResourceLocation selected() {
        TreeItem<Entry> item = tree.getSelectionModel().getSelectedItem();
        return item == null || item.getValue() == null ? null : item.getValue().location;
    }

    private void showActions() {
        ResourceLocation location = selected();
        boolean own = location != null && location.tier().editable();
        open.setDisable(location == null);
        copy.setDisable(location == null || own && location.isLoose());
        copy.setTooltip(own ? new Tooltip(texts.getString("game_files.copied")) : null);
    }

    private static boolean isOverride(ResourceLocation location, ResourceIndex resources) {
        return location.tier().editable() && resources.findOverridden(location.path()) != null;
    }

    private void updateTypes(String all) {
        ResourceIndex resources = Instance.getResources();
        if (resources == null || type.getItems().size() > 1) return;
        TreeSet<String> found = new TreeSet<>();
        for (ResourceLocation location : resources.all()) found.add(typeOf(location));
        found.remove("");
        type.getItems().addAll(found);
    }

    private static String typeOf(ResourceLocation location) {
        return FilenameUtils.getExtension(location.path()).toLowerCase(Locale.ROOT);
    }

    /** Shows the panel ready to type. */
    public void focusQuery() {
        search();
        Platform.runLater(query::requestFocus);
    }

    /** Searches again, also after files changed. */
    public void search() {
        ResourceIndex resources = Instance.getResources();
        if (resources == null) {
            count.setText(texts.getString("game_files.loading"));
            PauseTransition again = new PauseTransition(Duration.seconds(1));
            again.setOnFinished(e -> {
                if (getScene() != null) search();
            });
            again.play();
            return;
        }
        int own = ++searches;
        String wanted = query.getText().trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        String extension = type.getItems().indexOf(type.getValue()) <= 0 ? null : type.getValue();
        Origin from = origin.getValue();
        Thread thread = new Thread(() -> {
            List<ResourceLocation> found = resources.all().stream()
                    .filter(l -> (extension == null || typeOf(l).equals(extension)) && from.fits(l, resources)
                            && (wanted.isEmpty() || l.path().toLowerCase(Locale.ROOT).contains(wanted)))
                    .sorted(Comparator.comparing((ResourceLocation l) -> l.fileName().toLowerCase(Locale.ROOT)))
                    .toList();
            TreeItem<Entry> root = wanted.isEmpty() ? new Folder("", "", found) : new TreeItem<>();
            if (!wanted.isEmpty()) {
                root.getChildren().setAll(found.subList(0, Math.min(RESULTS, found.size())).stream()
                        .map(l -> new TreeItem<>(new Entry(l.fileName(), l, 0))).toList());
            }
            Platform.runLater(() -> {
                if (own != searches) return;
                ResourceLocation before = selected();
                tree.setRoot(root);
                root.setExpanded(true);
                if (before != null) select(before);
                count.setText(found.isEmpty() ? texts.getString("game_files.none")
                        : !wanted.isEmpty() && found.size() > RESULTS
                        ? texts.getString("game_files.count_shown").formatted(found.size(), RESULTS)
                        : texts.getString("game_files.count").formatted(found.size()));
            });
        }, "Search game files");
        thread.setDaemon(true);
        thread.start();
    }

    /** Selects a file again if its folder is open. */
    private void select(ResourceLocation location) {
        for (int row = 0; row < tree.getExpandedItemCount(); row++) {
            ResourceLocation other = tree.getTreeItem(row).getValue().location;
            if (other != null && other.path().equalsIgnoreCase(location.path())) {
                tree.getSelectionModel().select(row);
                return;
            }
        }
    }

    private static void open(ResourceLocation location) {
        if (location != null) Instance.openEditor(ResourceCache.fileOf(location), -1, -1);
    }

    private void copy(ResourceLocation location) {
        File file = location == null ? null : GameFiles.copyToMod(location);
        if (file != null) Instance.openEditor(file, -1, -1);
    }

    /** Sorts its files into folders when it is opened. */
    private final class Folder extends TreeItem<Entry> {

        private final String path;
        private List<ResourceLocation> files;

        /**
         * @param path  in lower case with a slash at the end, empty for the root
         * @param files everything below it, sorted by name
         */
        Folder(String name, String path, List<ResourceLocation> files) {
            super(new Entry(name, null, files.size()));
            this.path = path;
            this.files = files;
            String key = path.isEmpty() ? "" : path.substring(0, path.length() - 1);
            if (expanded.contains(key)) setExpanded(true);
            expandedProperty().addListener((obs, old, open) -> {
                if (open) expanded.add(key);
                else expanded.remove(key);
            });
        }

        @Override
        public boolean isLeaf() {
            return false;
        }

        @Override
        public ObservableList<TreeItem<Entry>> getChildren() {
            if (files != null) {
                List<ResourceLocation> all = files;
                files = null;
                Map<String, List<ResourceLocation>> folders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                List<TreeItem<Entry>> own = new ArrayList<>();
                for (ResourceLocation location : all) {
                    String full = location.path().replace('\\', '/');
                    int end = full.indexOf('/', path.length());
                    if (end < 0) own.add(new TreeItem<>(new Entry(location.fileName(), location, 0)));
                    else folders.computeIfAbsent(full.substring(path.length(), end), k -> new ArrayList<>()).add(location);
                }
                List<TreeItem<Entry>> children = new ArrayList<>();
                folders.forEach((name, content) -> children.add(
                        new Folder(name, path + name.toLowerCase(Locale.ROOT) + "/", content)));
                children.addAll(own);
                super.getChildren().setAll(children);
            }
            return super.getChildren();
        }
    }

    private final class Cell extends TreeCell<Entry> {

        Cell() {
            setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !isEmpty()) open(getItem().location);
            });
        }

        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            if (empty || entry == null) {
                setGraphic(null);
                return;
            }
            HBox row;
            if (entry.location == null) {
                row = new HBox(8, new Label(entry.name), badge(String.valueOf(entry.files)));
            } else {
                ResourceLocation location = entry.location;
                String source = location.describe();
                ResourceIndex resources = Instance.getResources();
                if (resources != null && isOverride(location, resources)) {
                    source += "  ·  " + texts.getString("game_files.override");
                }
                // In the folders its path is known already
                if (!query.getText().isBlank()) {
                    source += "  ·  " + location.path().substring(0, Math.max(0, location.path().lastIndexOf('/')));
                }
                VBox text = new VBox(new Label(location.fileName()), badge(source));
                text.setMinWidth(0);
                row = new HBox(8, IconManager.createIconView(IconManager.getIconForFile(location.fileName())), text);
            }
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            setGraphic(row);
        }

        private Label badge(String text) {
            Label label = new Label(text);
            label.getStyleClass().add("game-file-source");
            return label;
        }
    }
}
