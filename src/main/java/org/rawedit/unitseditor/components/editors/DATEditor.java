package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.util.Pair;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.components.cells.ProblemListCell;
import org.rawedit.unitseditor.data.OneOf;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.editor.SidebarItem;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.dat.DATFileParser;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATValueRecord;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.StringUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;
import java.util.zip.CRC32;

public class DATEditor extends BorderPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    private static final int MAX_VALUE_PREVIEW_LENGTH = 120;

    private final ArrayList<SidebarItem> sideBarItems = new ArrayList<>();
    private final ArrayList<Node> bottomBarItems = new ArrayList<>();

    // ─────────────
    // Components ──
    // ─────────────

    @FXML
    private TextField searchField;
    @FXML
    private ToggleButton searchKeysToggle;
    @FXML
    private ToggleButton searchValuesToggle;
    @FXML
    private Label entryCountLabel;

    @FXML
    private TableView<DATEntry> entryTable;
    @FXML
    private TableColumn<DATEntry, String> keyColumn;
    @FXML
    private TableColumn<DATEntry, String> valueColumn;

    @FXML
    private TextField keyField;
    @FXML
    private TextArea valueArea;
    @FXML
    private Label charCountLabel;
    @FXML
    private Label crcLabel;
    @FXML
    private Label languageLabel;

    @FXML
    private Button deleteButton;
    @FXML
    private Button revertButton;
    @FXML
    private Button applyButton;
    @FXML
    private Button saveButton;

    private Label statusLabel;

    private Label problemsNumberLabel;
    private ListView<String> problemsListView;

    // ─────────────
    // Attributes ──
    // ─────────────

    private ResourceBundle bundle;

    private final CountDownLatch initState = new CountDownLatch(1);

    private DATFile datFile;
    private String language = "–";
    private File file;

    /**
     * Flat list of all entries – backing data for the table.
     */
    private final ObservableList<DATEntry> allEntries = FXCollections.observableArrayList();
    private FilteredList<DATEntry> filteredEntries;

    private DATEntry selectedEntry = null;
    private boolean detailDirty = false;
    private boolean fileDirty = false;

    private final List<Consumer<Boolean>> unsavedListeners = new ArrayList<>();

    public DATEditor() {
        loadFXML();
        initialize();
        initSideBar();
        initBottomBar();
    }

    // -------------------------
    // Component Construction --
    // -------------------------

    /**
     * Loads the Copilot FXML layout file and applies it to this BorderPane. The FXML is loaded with language-specific
     * resource bundles.
     *
     * @throws RuntimeException if the FXML file cannot be found or loaded
     */
    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/dat_editor.fxml")
        );
        bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/dat_editor",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(bundle);
        loader.setController(this);

        try {
            BorderPane root = loader.load();
            setTop(root.getTop());
            setCenter(root.getCenter());
            setBottom(root.getBottom());
            getStyleClass().setAll(root.getStyleClass());
            this.setMinWidth(350);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Dat_Editor.fxml", e);
        }
    }

    private void initialize() {
        setupTable();
        setupSearch();
        setupDetailPanel();
        setupButtons();
    }

    private void initSideBar() {
        ToggleButton problemsButton = new ToggleButton();
        problemsButton.getStyleClass().add("icon-button");
        problemsButton.setStyle("-fx-padding: 4;");
        AnchorPane graphic = new AnchorPane();
        SvgImageView svgProblems = new SvgImageView();
        svgProblems.setFitWidth(16);
        svgProblems.setFitHeight(16);
        svgProblems.setPath("/org/rawedit/unitseditor/assets/icons/alert.svg");
        AnchorPane.setTopAnchor(svgProblems, 0.0);
        AnchorPane.setLeftAnchor(svgProblems, 0.0);
        AnchorPane.setRightAnchor(svgProblems, 0.0);
        AnchorPane.setBottomAnchor(svgProblems, 0.0);
        graphic.getChildren().add(svgProblems);
        problemsNumberLabel = new Label();
        problemsNumberLabel.getStyleClass().add("badge");
        problemsNumberLabel.setVisible(false);
        problemsNumberLabel.setText("");
        problemsNumberLabel.setTextAlignment(TextAlignment.CENTER);
        problemsNumberLabel.setAlignment(Pos.CENTER);
        AnchorPane.setTopAnchor(problemsNumberLabel, -5.0);
        AnchorPane.setRightAnchor(problemsNumberLabel, -5.0);
        graphic.getChildren().add(problemsNumberLabel);
        problemsButton.setGraphic(graphic);
        problemsButton.setTooltip(new Tooltip(bundle.getString("sidebar.problems")));

        VBox boxProblems = new VBox();
        boxProblems.setPadding(new Insets(8));
        boxProblems.setSpacing(8);
        Label titleProblems = new Label(bundle.getString("sidebar.problems"));
        titleProblems.getStyleClass().add("page-header");
        boxProblems.getChildren().add(titleProblems);
        problemsListView = new ListView<>();
        VBox.setVgrow(problemsListView, Priority.ALWAYS);
        boxProblems.getChildren().add(problemsListView);

        SidebarItem problemsItem = new SidebarItem(problemsButton, boxProblems, SidebarItem.RIGHT);
        this.sideBarItems.add(problemsItem);
    }

    private void initBottomBar() {
        statusLabel = new Label(bundle.getString("status.no_file"));
        bottomBarItems.add(statusLabel);
    }

    // ──────────────
    // Table Setup ──
    // ──────────────

    private void setupTable() {
        filteredEntries = new FilteredList<>(allEntries, e -> true);
        entryTable.setItems(filteredEntries);
        entryTable.setEditable(false);

        keyColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().key));
        valueColumn.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().value));

        // Truncate long values in table cell
        valueColumn.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String display = item.replace("\n", " ↵ ");
                    setText(display.length() > MAX_VALUE_PREVIEW_LENGTH ?
                            display.substring(0, MAX_VALUE_PREVIEW_LENGTH) + "…" : display);
                    setTooltip(item.length() > MAX_VALUE_PREVIEW_LENGTH ? new Tooltip(item) : null);
                }
            }
        });

        entryTable.getSelectionModel().selectedItemProperty().addListener((obs, old, neu) -> {
            if (detailDirty && old != null) {
                // Warn about unsaved detail changes
                if (!confirmDiscardDetailChanges()) {
                    Platform.runLater(() -> entryTable.getSelectionModel().select(old));
                    return;
                }
            }
            selectEntry(neu);
        });

        entryTable.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
    }

    // ───────────────
    // Search Setup ──
    // ───────────────

    private void setupSearch() {
        ToggleGroup group = new ToggleGroup();
        searchKeysToggle.setToggleGroup(group);
        searchValuesToggle.setToggleGroup(group);
        searchKeysToggle.setSelected(true);

        searchField.textProperty().addListener((obs, old, neu) -> applyFilter());
        searchKeysToggle.selectedProperty().addListener((obs, o, n) -> applyFilter());
        searchValuesToggle.selectedProperty().addListener((obs, o, n) -> applyFilter());
    }

    private void applyFilter() {
        String query = searchField.getText().trim().toLowerCase();
        boolean byKey = searchKeysToggle.isSelected();

        filteredEntries.setPredicate(entry -> {
            if (query.isEmpty()) return true;
            if (byKey) return entry.key.toLowerCase().contains(query);
            return entry.value.toLowerCase().contains(query);
        });

        updateCountLabel();
    }

    // ─────────────────────
    // Detail Panel Setup ──
    // ─────────────────────

    private void setupDetailPanel() {
        keyField.textProperty().addListener((obs, o, n) -> onDetailChanged());
        valueArea.textProperty().addListener((obs, o, n) -> {
            charCountLabel.setText(
                    bundle.getString("value_field.character_count").formatted(valueArea.getText().length())
            );
            onDetailChanged();
        });
        charCountLabel.setText(bundle.getString("value_field.character_count").formatted(0));
    }

    private void onDetailChanged() {
        if (selectedEntry == null) return;
        boolean changed = !keyField.getText().equals(selectedEntry.key)
                || !valueArea.getText().equals(selectedEntry.value);
        detailDirty = changed;
        applyButton.setDisable(!changed);
        revertButton.setDisable(!changed);
    }

    // ──────────
    // Buttons ──
    // ──────────

    private void setupButtons() {
        applyButton.setOnAction(e -> applyDetailChanges());
        revertButton.setOnAction(e -> revertDetailChanges());
        deleteButton.setOnAction(e -> deleteSelectedEntry());
        saveButton.setOnAction(e -> save());
    }

    // ──────────────────
    // Entry Selection ──
    // ──────────────────

    private void selectEntry(DATEntry entry) {
        selectedEntry = entry;
        detailDirty = false;

        if (entry == null) {
            keyField.clear();
            valueArea.clear();
            charCountLabel.setText(bundle.getString("value_field.character_count").formatted(0));
            crcLabel.setText("–");
            deleteButton.setDisable(true);
            applyButton.setDisable(true);
            revertButton.setDisable(true);
            return;
        }

        keyField.setText(entry.key);
        valueArea.setText(entry.value);
        charCountLabel.setText(bundle.getString("value_field.character_count").formatted(entry.value.length()));
        crcLabel.setText("0x" + Long.toHexString(crc32(entry.key)).toUpperCase());
        deleteButton.setDisable(false);
        applyButton.setDisable(true);
        revertButton.setDisable(true);
    }

    @FXML
    private void onAddEntry() {
        Dialog<Pair<String, String>> dialog = buildAddEntryDialog();
        Optional<Pair<String, String>> result = dialog.showAndWait();
        result.ifPresent(pair -> {
            String key = pair.getKey().trim();
            String value = pair.getValue();

            if (key.isEmpty()) {
                showError(bundle.getString("error.key_empty"));
                return;
            }

            // Check duplicate
            boolean duplicate = allEntries.stream().anyMatch(e -> e.key.equalsIgnoreCase(key));
            if (duplicate) {
                showError(bundle.getString("error.key_already_exists").formatted(key));
                return;
            }

            datFile.addEntry(key, value);
            DATEntry newEntry = new DATEntry(key, value);
            allEntries.add(newEntry);
            updateCountLabel();
            markFileDirty();

            // Select new entry
            entryTable.getSelectionModel().select(newEntry);
            entryTable.scrollTo(newEntry);
            setStatus(bundle.getString("status.added").formatted(key));
        });
    }

    private void deleteSelectedEntry() {
        if (selectedEntry == null) return;

        Alert confirm = new DialogBuilder()
                .setAlertType(Alert.AlertType.CONFIRMATION)
                .setTitle(bundle.getString("delete_entry.title"))
                .setHeaderText(bundle.getString("delete_entry.header").formatted(selectedEntry.key))
                .setContentText(bundle.getString("delete_entry.content"))
                .build();

        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                datFile.removeEntry(selectedEntry.key);
                allEntries.remove(selectedEntry);
                updateCountLabel();
                markFileDirty();
                setStatus(bundle.getString("status.deleted").formatted(selectedEntry.key));
                selectEntry(null);
            }
        });
    }

    private void applyDetailChanges() {
        if (selectedEntry == null || !detailDirty) return;

        String newKey = keyField.getText().trim();
        String newValue = valueArea.getText();

        if (newKey.isEmpty()) {
            showError(bundle.getString("error.key_empty"));
            return;
        }

        // Check duplicate key (excluding current entry)
        boolean conflict = allEntries.stream()
                .filter(e -> e != selectedEntry)
                .anyMatch(e -> e.key.equalsIgnoreCase(newKey));
        if (conflict) {
            showError(bundle.getString("error.key_already_exists").formatted(newKey));
            return;
        }

        // Update model
        datFile.removeEntry(selectedEntry.key);
        datFile.addEntry(newKey, newValue);

        // Update observable entry in place
        int idx = allEntries.indexOf(selectedEntry);
        DATEntry updated = new DATEntry(newKey, newValue);
        allEntries.set(idx, updated);
        selectedEntry = updated;

        detailDirty = false;
        applyButton.setDisable(true);
        revertButton.setDisable(true);
        crcLabel.setText("0x" + Long.toHexString(crc32(newKey)).toUpperCase());
        markFileDirty();
        setStatus(bundle.getString("status.updated").formatted(newKey));
    }

    private void revertDetailChanges() {
        if (selectedEntry == null) return;
        keyField.setText(selectedEntry.key);
        valueArea.setText(selectedEntry.value);
        detailDirty = false;
        applyButton.setDisable(true);
        revertButton.setDisable(true);
    }

    // ───────────────
    // Analyze File ──
    // ───────────────

    private void analyzeDAT() {
        problemsListView.getItems().clear();
        problemsNumberLabel.setVisible(false);
        // Check if file is masterTextFile
        if (file.getName().toLowerCase().startsWith("mastertextfile_")) {
            DATLanguageCollection languageCollection = Instance.getLanguageCollection();
            String[] languages = languageCollection.getLanguages();
            int highestProblem = 0;
            int count = 0;
            // Find differences
            for (String language : languages) {
                if (language.equalsIgnoreCase(this.language)) continue;
                DATFile compareFile = languageCollection.getDAT(language);
                // Find Missing Keys
                List<DATKeyRecord> missingKeys = datFile.getKeyTable().stream()
                        .filter(k -> !compareFile.getKeyTable().contains(k))
                        .toList();
                // Find Empty Text
                List<DATKeyRecord> emptyValues = datFile.getKeyTable().stream()
                        .filter(k -> {
                            String value = compareFile.getValue(k.key);
                            return value == null || value.trim().isEmpty();
                        })
                        .toList();
                // FIND T0D0: Text
                List<DATKeyRecord> todoValues = datFile.getKeyTable().stream()
                        .filter(k -> {
                            String value = compareFile.getValue(k.key);
                            return value != null && value.trim().toLowerCase().startsWith("todo:");
                        })
                        .toList();
                if (missingKeys.size() + emptyValues.size() + todoValues.size() > 0) {
                    problemsListView.getItems().add("Language: %s".formatted(StringUtil.toTitleCase(language, "_")));
                    problemsListView.getItems().addAll(missingKeys.stream()
                            .map(k -> "\"%s\" defined in %s but not in %s"
                                    .formatted(k.key, this.language.toUpperCase(), language.toUpperCase()))
                            .toList()
                    );
                    if (!missingKeys.isEmpty() && highestProblem < 2) highestProblem = 2;
                    problemsListView.getItems().addAll(emptyValues.stream()
                            .map(k -> "\"%s\" has empty value in %s"
                                    .formatted(k.key, language.toUpperCase()))
                            .toList()
                    );
                    if (!emptyValues.isEmpty() && highestProblem < 1) highestProblem = 1;
                    problemsListView.getItems().addAll(todoValues.stream()
                            .map(k -> "\"%s\" has TODO value in %s"
                                    .formatted(k.key, language.toUpperCase()))
                            .toList()
                    );
                    problemsNumberLabel.setVisible(true);
                    count += missingKeys.size() + emptyValues.size() + todoValues.size();
                }
            }
            problemsNumberLabel.setText(String.valueOf(count));
            switch (highestProblem) {
                case 2 -> problemsNumberLabel.setStyle("-fx-background-color: red; -fx-text-fill: white;");
                case 1 -> problemsNumberLabel.setStyle("-fx-background-color: orange; -fx-text-fill: white;");
                case 0 -> problemsNumberLabel.setStyle("-fx-background-color: white; -fx-text-fill: black;");
            }
        }
    }

    // ─────────
    // Helper ──
    // ─────────

    private Dialog<Pair<String, String>> buildAddEntryDialog() {
        Dialog<Pair<String, String>> dialog = new DialogBuilder().buildGenericDialog();
        dialog.setTitle(bundle.getString("add_entry.title"));
        dialog.setHeaderText(bundle.getString("add_entry.header"));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        TextField keyInput = new TextField();
        TextField valueInput = new TextField();
        keyInput.setPromptText(bundle.getString("add_entry.key.placeholder"));
        valueInput.setPromptText(bundle.getString("add_entry.value.placeholder"));
        keyInput.setPrefWidth(300);
        valueInput.setPrefWidth(300);

        grid.add(new Label(bundle.getString("key") + ":"), 0, 0);
        grid.add(keyInput, 1, 0);
        grid.add(new Label(bundle.getString("value") + ":"), 0, 1);
        grid.add(valueInput, 1, 1);

        dialog.getDialogPane().setContent(grid);
        Platform.runLater(keyInput::requestFocus);

        dialog.setResultConverter(btn ->
                btn == ButtonType.OK ? new Pair<>(keyInput.getText(), valueInput.getText()) : null);

        return dialog;
    }

    private boolean confirmDiscardDetailChanges() {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.CONFIRMATION)
                .setTitle(bundle.getString("discard_changes.title"))
                .setHeaderText(bundle.getString("discard_changes.header"))
                .build();
        alert.getButtonTypes().setAll(ButtonType.YES, ButtonType.NO);
        return alert.showAndWait().map(b -> b == ButtonType.YES).orElse(false);
    }

    private void markFileDirty() {
        fileDirty = true;
        unsavedListeners.forEach(l -> l.accept(true));
        analyzeDAT();
    }

    private void updateCountLabel() {
        int shown = filteredEntries.size();
        int total = allEntries.size();
        entryCountLabel.setText(shown == total
                ? bundle.getString("entry_count").formatted(total)
                : bundle.getString("entry_count.filtered").formatted(shown, total)
        );
    }

    private void setStatus(String msg) {
        Platform.runLater(() -> statusLabel.setText(msg));
    }

    private void showError(String msg) {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.ERROR)
                .setTitle(bundle.getString("name"))
                .setContentText(msg)
                .build();
        alert.showAndWait();
    }

    private long crc32(String key) {
        CRC32 crc = new CRC32();
        crc.update(key.getBytes());
        return crc.getValue();
    }

    // ─────────
    // Editor ──
    // ─────────

    @Override
    public void loadFile(File file) {
        this.file = file;
        boolean isMasterTextFile = file.getName().toLowerCase().startsWith("mastertextfile_");
        if (isMasterTextFile) {
            this.language = file.getName().toLowerCase()
                    .replace("mastertextfile_", "").replace(".dat", "");
        }

        setStatus(bundle.getString("status.loading").formatted(file.getName()));

        String uuid = UUID.randomUUID().toString();
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(uuid, bundle.getString("notification.load").formatted(file.getName()));
        notification.setIndeterminate(true);

        new Thread(() -> {
            // Async load the DAT File
            if (isMasterTextFile && Arrays.asList(Instance.getLanguageCollection().getLanguages()).contains(language)) {
                this.datFile = Instance.getLanguageCollection().getDAT(language);
            } else {
                DATFileParser parser = new DATFileParser();
                this.datFile = parser.parseFile(file);
            }

            Platform.runLater(() -> {
                if (datFile == null) {
                    setStatus(bundle.getString("status.failed_to_load").formatted(file.getName()));
                    return;
                }

                allEntries.clear();
                ArrayList<DATKeyRecord> keys = datFile.getKeyTable();
                for (DATKeyRecord keyRecord : keys) {
                    allEntries.add(new DATEntry(keyRecord.key, datFile.getValue(keyRecord.key)));
                }

                languageLabel.setText(language.substring(0, 1).toUpperCase() + language.substring(1));
                fileDirty = false;
                updateCountLabel();
                applyFilter();
                analyzeDAT();
                setStatus(bundle.getString("status.loaded").formatted(file.getName(), allEntries.size()));
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(notification.getId());
                initState.countDown();
            });
        }, "dat-loading-thread").start();
    }

    @Override
    public void save() {
        if (datFile == null || file == null) return;

        // If there are unapplied detail changes, ask
        if (detailDirty) {
            Alert alert = new DialogBuilder()
                    .setAlertType(Alert.AlertType.CONFIRMATION)
                    .setTitle(bundle.getString("unapplied_changes.title"))
                    .setHeaderText(bundle.getString("unapplied_changes.header"))
                    .setContentText(bundle.getString("unapplied_changes.content"))
                    .build();
            ButtonType applyBtn = new ButtonType(bundle.getString("apply_and_save"));
            ButtonType skipBtn = new ButtonType(bundle.getString("save_without_applying"));
            ButtonType cancelBtn = ButtonType.CANCEL;
            alert.getButtonTypes().setAll(applyBtn, skipBtn, cancelBtn);

            Optional<ButtonType> result = alert.showAndWait();
            if (result.isEmpty() || result.get() == cancelBtn) return;
            if (result.get() == applyBtn) applyDetailChanges();
        }

        String uuid = UUID.randomUUID().toString();
        ProgressNotification notification = ProgressNotificationManager.getInstance()
                .createNotification(uuid, bundle.getString("notification.save").formatted(file.getName()));
        notification.setIndeterminate(true);

        setStatus(bundle.getString("status.saving"));
        new Thread(() -> {
            try {
                Files.write(file.toPath(), datFile.getBytes());
                Platform.runLater(() -> {
                    fileDirty = false;
                    unsavedListeners.forEach(l -> l.accept(false));
                    setStatus(bundle.getString("status.saved").formatted(file.getName()));
                });
            } catch (Exception e) {
                log.error(e);
                Platform.runLater(() -> showError("Save failed: " + e.getMessage()));
            }
            Platform.runLater(() -> {
                saveButton.setDisable(false);
                ProgressNotificationManager.getInstance().removeNotification(notification.getId());
            });
        }, "dat-saving-thread").start();
    }

    @Override
    public void saveAs(File file) {
        this.file = file;
        save();
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return fileDirty;
    }

    @Override
    public File getCurrentFile() {
        return file;
    }

    @Override
    public void dispose() {
        // Nothing to do
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        if (destination.is(String.class)) {
            String key = (String) destination.get();
            new Thread(() -> {
                // Wait until file is ready
                try {
                    initState.await();
                } catch (InterruptedException e) {
                    log.error(e);
                    return;
                }
                Platform.runLater(() -> {
                    int index = datFile.getKeyTable().indexOf(new DATKeyRecord(key));
                    entryTable.getSelectionModel().select(index);
                    entryTable.scrollTo(index);
                });
            }).start();
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        unsavedListeners.add(listener);
    }

    @Override
    public SidebarItem[] sidebarItems() {
        return this.sideBarItems.toArray(SidebarItem[]::new);
    }

    @Override
    public Node[] bottomBarItems() {
        return this.bottomBarItems.toArray(Node[]::new);
    }

    // ───────────────────
    // Internal Classes ──
    // ───────────────────

    /**
     * Flat view of a key-value pair for the TableView.
     */
    public static class DATEntry {
        public final String key;
        public final String value;

        public DATEntry(String key, String value) {
            this.key = key;
            this.value = value;
        }
    }
}
