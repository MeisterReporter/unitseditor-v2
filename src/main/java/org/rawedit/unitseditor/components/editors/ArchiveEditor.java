package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.petroglyph.files.meg.MegArchive;
import org.rawedit.unitseditor.petroglyph.files.meg.MegEntry;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Shows the files of a MEG archive, opens and extracts them, and adds, replaces, renames and removes files. Nothing is
 * written before the archive is saved.
 */
public class ArchiveEditor extends AssetEditor<MegArchive> {

    /**
     * A file of the archive.
     *
     * @param name  its path with slashes
     * @param entry its place in the archive, or null for a file that was added since it was saved
     * @param added the file on disk that was added, or null
     */
    private record Item(String name, MegEntry entry, File added) {

        String fileName() {
            return name.substring(name.lastIndexOf('/') + 1);
        }

        String folder() {
            return name.substring(0, Math.max(0, name.lastIndexOf('/')));
        }

        String type() {
            return FilenameUtils.getExtension(name).toLowerCase(Locale.ROOT);
        }

        long size() {
            return entry != null ? entry.size() : added.length();
        }

        String key() {
            return name.toLowerCase(Locale.ROOT);
        }
    }

    private final ObservableList<Item> items = FXCollections.observableArrayList();
    private final FilteredList<Item> filtered = new FilteredList<>(items);
    private final TableView<Item> table = new TableView<>();
    private final TextField searchField = new TextField();
    private final PauseTransition searchDelay = new PauseTransition(Duration.millis(150));
    private final Label countLabel = new Label();
    private final Label filesValue;
    private final Label sizeValue;
    private final Label typesValue;
    private final Label loadedHint = EditorUi.hint("");
    private final TextField nameField = new TextField();
    private final VBox selectionSection;
    private final Button openButton;
    private final Button copyButton;
    private final Button replaceButton;
    private final Button removeButton;
    private MegArchive archive;

    public ArchiveEditor() {
        super("archive_editor", true);
        searchField.setPromptText(text("search"));
        searchField.getStyleClass().add("search-field");
        searchField.setPrefWidth(280);
        searchField.textProperty().addListener((obs, old, value) -> searchDelay.playFromStart());
        searchDelay.setOnFinished(event -> applyFilter());
        countLabel.getStyleClass().add("small");
        removeButton = EditorUi.iconButton("delete", text("remove"), this::remove);
        toolbar.getChildren().addAll(EditorUi.iconButton("add", text("add"), this::addFiles), removeButton,
                EditorUi.separator(), EditorUi.icon("search", 16), searchField, countLabel);

        table.getColumns().add(column("column.name", 260, Item::fileName));
        table.getColumns().add(column("column.folder", 280, Item::folder));
        table.getColumns().add(column("column.type", 70, Item::type));
        TableColumn<Item, Long> size = new TableColumn<>(text("column.size"));
        size.setMinWidth(80);
        size.setPrefWidth(90);
        size.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().size()));
        size.setCellFactory(each -> new TableCell<>() {
            @Override
            protected void updateItem(Long value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : EditorUi.formatSize(value));
            }
        });
        table.getColumns().add(size);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_SUBSEQUENT_COLUMNS);
        table.setFixedCellSize(28);
        table.setPlaceholder(new Label(text("empty")));
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        SortedList<Item> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setRowFactory(each -> {
            TableRow<Item> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) open(row.getItem());
            });
            return row;
        });
        table.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.DELETE) remove();
            else if (event.getCode() == KeyCode.ENTER) openSelected();
            else return;
            event.consume();
        });
        table.getSelectionModel().getSelectedItems().addListener((ListChangeListener<Item>) c -> updateSelection());
        table.setContextMenu(new ContextMenu(menuItem("open", this::openSelected),
                menuItem("copy_to_mod", this::copyToMod), menuItem("extract", () -> extract(selected())),
                menuItem("replace", this::replace), menuItem("remove", this::remove)));
        content.getChildren().add(table);
        setOnDragOver(event -> {
            if (event.getDragboard().hasFiles()) event.acceptTransferModes(TransferMode.COPY);
            event.consume();
        });
        setOnDragDropped(event -> {
            event.setDropCompleted(event.getDragboard().hasFiles());
            if (event.getDragboard().hasFiles()) add(event.getDragboard().getFiles());
            event.consume();
        });

        Label nameLabel = new Label(text("path"));
        nameLabel.getStyleClass().add("field-name");
        nameField.setOnAction(event -> rename());
        nameField.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) rename();
        });
        openButton = EditorUi.actionButton("editor/open_external", text("open"), this::openSelected);
        copyButton = EditorUi.actionButton("content_copy", text("copy_to_mod"), this::copyToMod);
        replaceButton = EditorUi.actionButton("editor/import", text("replace"), this::replace);
        selectionSection = EditorUi.section(text("selection"), nameLabel, nameField, openButton, copyButton,
                EditorUi.actionButton("editor/export", text("extract"), () -> extract(selected())), replaceButton);
        GridPane info = EditorUi.fields();
        filesValue = EditorUi.addValue(info, text("files"));
        sizeValue = EditorUi.addValue(info, text("column.size"));
        typesValue = EditorUi.addValue(info, text("types"));
        typesValue.setWrapText(true);
        VBox file = EditorUi.section(text("archive"), info, loadedHint,
                EditorUi.actionButton("editor/export", text("extract_all"), () -> extract(List.copyOf(items))),
                EditorUi.actionButton("add", text("add_folder"), this::addFolder));
        file.getStyleClass().add("last");
        sidePanel.getChildren().addAll(selectionSection, file);
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                find(false);
                event.consume();
            }
        });
        finishLayout();
        updateSelection();
    }

    private TableColumn<Item, String> column(String key, double width, Function<Item, String> value) {
        TableColumn<Item, String> column = new TableColumn<>(text(key));
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        column.setComparator(String.CASE_INSENSITIVE_ORDER);
        return column;
    }

    private MenuItem menuItem(String key, Runnable action) {
        MenuItem item = new MenuItem(text(key));
        item.setOnAction(event -> action.run());
        return item;
    }

    @Override
    public boolean canFind(boolean replace) {
        return !replace;
    }

    @Override
    public void find(boolean replace) {
        searchField.requestFocus();
        searchField.selectAll();
    }

    // ----------
    // Content --
    // ----------

    @Override
    protected MegArchive readFile(File file) throws IOException {
        return MegArchive.open(file);
    }

    @Override
    protected MegArchive read(byte[] data, String fileName) throws IOException {
        throw new IOException("An archive cannot be inside of another one");
    }

    @Override
    protected void show(MegArchive archive) {
        this.archive = archive;
        items.setAll(archive.sources().keySet().stream().map(archive::find)
                .map(entry -> new Item(entry.name().replace('\\', '/'), entry, null))
                .sorted(Comparator.comparing(Item::key)).toList());
        ResourceIndex resources = Instance.getResources();
        boolean own = getCurrentFile().toPath().startsWith(Instance.project.data().toPath());
        loadedHint.setText(text(ResourceIndex.tierArchives(Instance.project.data(), false).contains(getCurrentFile())
                ? "loaded" : "not_loaded"));
        EditorUi.setShown(loadedHint, own && resources != null);
        updateInfo();
    }

    @Override
    protected byte[] write() {
        throw new UnsupportedOperationException("Archives are written in parts");
    }

    @Override
    protected void writeFiles(File target) throws IOException {
        Map<String, MegArchive.Source> content = new LinkedHashMap<>();
        for (Item item : items) {
            content.put(item.name, item.entry != null ? MegArchive.Source.of(archive, item.entry)
                    : MegArchive.Source.of(item.added));
        }
        MegArchive.write(target, content);
    }

    @Override
    protected void onSaved(File target) {
        try {
            // The places in the file are new, so the old edits can no longer be undone
            Item selected = table.getSelectionModel().getSelectedItem();
            show(MegArchive.open(target));
            clearEdits();
            if (selected != null) select(selected.key());
            Instance.updateIndexingData(List.of(target));
        } catch (IOException e) {
            showError(e);
        }
    }

    private void applyFilter() {
        String wanted = searchField.getText().trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        filtered.setPredicate(wanted.isEmpty() ? null : item -> item.key().contains(wanted));
        updateInfo();
    }

    private void updateInfo() {
        countLabel.setText(filtered.size() == items.size() ? text("count", items.size())
                : text("count_of", filtered.size(), items.size()));
        filesValue.setText("%,d".formatted(items.size()));
        sizeValue.setText(EditorUi.formatSize(items.stream().mapToLong(Item::size).sum()));
        Map<String, Integer> types = new HashMap<>();
        for (Item item : items) types.merge(item.type(), 1, Integer::sum);
        typesValue.setText(String.join(", ", types.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(6)
                .map(e -> e.getKey() + " (" + e.getValue() + ")").toList()));
    }

    private List<Item> selected() {
        return List.copyOf(table.getSelectionModel().getSelectedItems());
    }

    private void updateSelection() {
        List<Item> selected = selected();
        removeButton.setDisable(selected.isEmpty());
        EditorUi.setShown(selectionSection, !selected.isEmpty());
        boolean one = selected.size() == 1;
        nameField.setText(one ? selected.getFirst().name : text("selected", selected.size()));
        nameField.setDisable(!one);
        openButton.setDisable(!one);
        replaceButton.setDisable(!one);
        copyButton.setDisable(selected.stream().anyMatch(item -> item.entry == null));
    }

    private void select(String key) {
        for (Item item : table.getItems()) {
            if (!item.key().equals(key)) continue;
            table.getSelectionModel().clearAndSelect(table.getItems().indexOf(item));
            table.scrollTo(item);
            return;
        }
    }

    // --------
    // Edits --
    // --------

    private void change(List<Item> after) {
        List<Item> before = List.copyOf(items);
        List<Item> sorted = after.stream().sorted(Comparator.comparing(Item::key)).toList();
        items.setAll(sorted);
        updateInfo();
        pushEdit(Edit.of(() -> restore(before), () -> restore(sorted)));
    }

    private void restore(List<Item> state) {
        items.setAll(state);
        updateInfo();
    }

    private void remove() {
        List<Item> selected = selected();
        if (selected.isEmpty()) return;
        List<Item> left = new ArrayList<>(items);
        left.removeAll(new java.util.HashSet<>(selected));
        change(left);
    }

    private void rename() {
        List<Item> selected = selected();
        String name = nameField.getText().trim().replace('\\', '/').replaceAll("/+", "/");
        if (selected.size() != 1 || name.equals(selected.getFirst().name)) return;
        Item item = selected.getFirst();
        Item renamed = new Item(name, item.entry, item.added);
        if (name.isEmpty() || name.startsWith("/") || name.endsWith("/")
                || items.stream().anyMatch(i -> i != item && i.key().equals(renamed.key()))) {
            setStatus(text("name_invalid", name));
            nameField.setText(item.name);
            return;
        }
        List<Item> after = new ArrayList<>(items);
        after.set(after.indexOf(item), renamed);
        change(after);
        select(renamed.key());
    }

    private void replace() {
        List<Item> selected = selected();
        if (selected.size() != 1) return;
        Item item = selected.getFirst();
        File file = chooseOpenFile(text("replace"), new FileChooser.ExtensionFilter(item.type(),
                "*." + item.type(), "*." + item.type().toUpperCase(Locale.ROOT)));
        if (file == null) return;
        List<Item> after = new ArrayList<>(items);
        after.set(after.indexOf(item), new Item(item.name, null, file));
        change(after);
        select(item.key());
    }

    private void addFiles() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(text("add"));
        chooser.setInitialDirectory(Instance.project.data());
        List<File> files = chooser.showOpenMultipleDialog(getScene().getWindow());
        if (files != null) add(files);
    }

    private void addFolder() {
        File folder = chooseFolder(text("add_folder"));
        if (folder != null) add(List.of(folder));
    }

    private File chooseFolder(String title) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        chooser.setInitialDirectory(Instance.project.data());
        return chooser.showDialog(getScene().getWindow());
    }

    /** Adds files and whole folders. Those with the path of an existing one replace it. */
    private void add(List<File> added) {
        String folder = selected().isEmpty() ? "DATA" : selected().getFirst().folder();
        runInBackground(() -> {
            Map<String, Item> result = new LinkedHashMap<>();
            for (File file : added) {
                List<File> files = file.isDirectory() ? FileUtil.listFilesRecursively(file, "") : List.of(file);
                for (File each : files) {
                    Item item = new Item(archivePath(each, file.getParentFile(), folder), null, each);
                    result.put(item.key(), item);
                }
            }
            return result;
        }, result -> {
            if (result.isEmpty()) return;
            List<Item> after = new ArrayList<>(items);
            after.removeIf(item -> result.containsKey(item.key()));
            after.addAll(result.values());
            change(after);
            select(result.values().iterator().next().key());
        });
    }

    /** The path below the last folder called Data, or in the folder of the selected file if there is none. */
    private static String archivePath(File file, File base, String folder) {
        Path path = file.toPath().toAbsolutePath();
        for (int i = path.getNameCount() - 2; i >= 0; i--) {
            if (path.getName(i).toString().equalsIgnoreCase("data")) {
                return ("DATA/" + path.subpath(i + 1, path.getNameCount())).replace('\\', '/').toUpperCase(Locale.ROOT);
            }
        }
        String relative = base.toPath().toAbsolutePath().relativize(path).toString().replace('\\', '/');
        return (folder.isEmpty() ? relative : folder + "/" + relative).toUpperCase(Locale.ROOT);
    }

    // ----------
    // Reading --
    // ----------

    private void openSelected() {
        if (selected().size() == 1) open(selected().getFirst());
    }

    private void open(Item item) {
        try {
            Instance.openEditor(item.added != null ? item.added : ResourceCache.extract(location(item)), -1, -1);
        } catch (IOException e) {
            showError(e);
        }
    }

    private ResourceLocation location(Item item) {
        ResourceIndex resources = Instance.getResources();
        File data = getCurrentFile().getParentFile();
        DataTier tier = resources == null ? null : resources.tiers().stream()
                .filter(t -> getCurrentFile().toPath().startsWith(t.data().toPath())).findFirst().orElse(null);
        if (tier == null) tier = new DataTier(data.getName(), DataTier.Kind.BASE_MOD, data);
        String path = item.name.replaceFirst("(?i)^data/", "Data/");
        return new ResourceLocation(path, tier, null, archive, item.entry);
    }

    /** Puts the files beside the archive as loose ones, which the game prefers. */
    private void copyToMod() {
        List<ResourceLocation> locations = selected().stream().filter(i -> i.entry != null).map(this::location)
                .filter(l -> l.path().startsWith("Data/")).toList();
        runInBackground(() -> {
            List<File> copied = new ArrayList<>();
            for (ResourceLocation location : locations) {
                File target = FileUtil.findSubFile(Instance.project.data(), location.path().substring(5));
                if (!target.exists()) copied.add(ResourceCache.copyToProject(location, Instance.project.data()));
            }
            Instance.updateIndexingData(copied);
            return copied;
        }, copied -> setStatus(text("copied", copied.size(), locations.size() - copied.size())));
    }

    private void extract(List<Item> wanted) {
        if (wanted.isEmpty()) return;
        File folder = chooseFolder(text("extract"));
        if (folder == null) return;
        MegArchive source = archive;
        runInBackground(() -> {
            Path root = folder.toPath().toAbsolutePath().normalize();
            for (Item item : wanted) {
                Path target = root.resolve(item.name).normalize();
                // Names come from a file that anybody can publish
                if (!target.startsWith(root)) throw new IOException(text("name_invalid", item.name));
                Files.createDirectories(target.getParent());
                try (OutputStream out = Files.newOutputStream(target)) {
                    if (item.entry != null) out.write(source.read(item.entry));
                    else Files.copy(item.added.toPath(), out);
                }
            }
            return wanted.size();
        }, count -> setStatus(text("extracted", count, folder.getName())));
    }
}
