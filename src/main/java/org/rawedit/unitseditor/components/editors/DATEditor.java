package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.petroglyph.files.dat.DATFileParser;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATEntry;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.StringUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Editor for localisation files ({@code MasterTextFile_*.dat}, {@code CreditsText_*.dat}): a searchable table of all
 * texts and the selected entry in the side panel, whose changes are taken over while typing.
 * <p>
 * The editor works on its own copy of the file; the texts used by the other editors change when it is saved.
 */
public class DATEditor extends AssetEditor<DATFile> {

    /**
     * Results of the checks.
     *
     * @param empty      keys without text
     * @param duplicates keys that exist more than once; the game shows only one of their texts
     * @param missing    entries of other languages whose keys are missing here, by language
     */
    private record Findings(Set<String> empty, Set<String> duplicates, Map<String, List<DATEntry>> missing) {
    }

    private final ObservableList<DATEntry> rows = FXCollections.observableArrayList();
    private final FilteredList<DATEntry> filtered = new FilteredList<>(rows);
    private final SortedList<DATEntry> sorted = new SortedList<>(filtered);
    private final TableView<DATEntry> table = new TableView<>(sorted);
    private final TableColumn<DATEntry, String> keyColumn;

    private final TextField searchField = new TextField();
    private final Label countLabel = new Label();
    private final Button removeButton;
    private final Button upButton;
    private final Button downButton;

    private final VBox entrySection;
    private final TextField keyField = new TextField();
    private final TextArea valueArea = new TextArea();
    private final Label keyHint = EditorUi.hint("");
    private final Label detailLabel = EditorUi.hint("");
    private final Label selectionHint;

    private final VBox checkSection;
    private final VBox checkList = new VBox(6);
    private final ToggleGroup checkGroup = new ToggleGroup();
    private final Label languageValue;
    private final Label entriesValue;
    private final Label orderValue;
    private final PauseTransition checkDelay = new PauseTransition(Duration.millis(400));
    private final PauseTransition searchDelay = new PauseTransition(Duration.millis(150));

    private DATFile file;
    /** Index of the entry in the side panel, -1 if there is none. */
    private int current = -1;
    /** Stays visible while it is edited, even if it does not match the search any more. */
    private DATEntry pinned;
    private Set<String> checkedKeys;
    private boolean updating = false;
    /** The entries before the user started to type; further characters belong to the same edit. */
    private TypingEdit typing;

    /** An edit that grows while the user types. */
    private final class TypingEdit implements Edit {
        private final int index;
        private final String before;
        private String after;

        private TypingEdit(int index, String before) {
            this.index = index;
            this.before = before;
        }

        @Override
        public void undo() {
            typing = null;
            setValue(index, before);
            show(index);
        }

        @Override
        public void redo() {
            setValue(index, after);
            show(index);
        }

        private void show(int index) {
            select(index);
            showEntry(index);
        }
    }

    public DATEditor() {
        super("dat_editor", true);
        searchField.setPromptText(text("search.prompt"));
        searchField.getStyleClass().add("search-field");
        searchField.setPrefWidth(280);
        searchDelay.setOnFinished(event -> applyFilter());
        searchField.textProperty().addListener((obs, old, value) -> searchDelay.playFromStart());
        countLabel.getStyleClass().add("small");
        HBox.setMargin(countLabel, new Insets(0, 0, 0, 8));
        removeButton = EditorUi.iconButton("delete", text("entry.remove"), this::removeEntries);
        upButton = EditorUi.iconButton("keyboard_arrow_up", text("entry.move_up"), () -> move(-1));
        downButton = EditorUi.iconButton("keyboard_arrow_down", text("entry.move_down"), () -> move(1));
        toolbar.getChildren().addAll(
                EditorUi.iconButton("add", text("entry.add"), this::addEntry), removeButton, upButton, downButton,
                EditorUi.separator(), EditorUi.icon("search", 16), searchField, countLabel
        );
        HBox.setMargin(searchField, new Insets(0, 0, 0, 4));

        keyColumn = column(text("key"), DATEntry::key);
        keyColumn.setPrefWidth(330);
        TableColumn<DATEntry, String> valueColumn = column(text("value"), DATEntry::value);
        valueColumn.setPrefWidth(600);
        table.getColumns().add(keyColumn);
        table.getColumns().add(valueColumn);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label(text("table.empty")));
        table.setFixedCellSize(28);
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        table.getSelectionModel().selectedIndexProperty().addListener((obs, old, index) -> {
            if (!updating) {
                showEntry(index.intValue() < 0 ? -1 : sourceIndex(index.intValue()));
            }
        });
        table.getSelectionModel().getSelectedIndices().addListener(
                (ListChangeListener<Integer>) change -> updateActions());
        table.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.DELETE) {
                removeEntries();
                event.consume();
            } else if (event.getCode() == KeyCode.ENTER) {
                valueArea.requestFocus();
                event.consume();
            }
        });
        sorted.comparatorProperty().bind(table.comparatorProperty());
        content.getChildren().add(table);

        // The selected entry
        Label keyLabel = new Label(text("key"));
        keyLabel.getStyleClass().add("field-name");
        Label valueLabel = new Label(text("value"));
        valueLabel.getStyleClass().add("field-name");
        keyHint.getStyleClass().add("warning");
        EditorUi.setShown(keyHint, false);
        keyField.textProperty().addListener((obs, old, key) -> {
            if (!updating) checkKey(key);
        });
        keyField.setOnAction(event -> renameEntry());
        keyField.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) renameEntry();
        });
        valueArea.setWrapText(true);
        valueArea.setPrefRowCount(9);
        valueArea.textProperty().addListener((obs, old, value) -> {
            if (!updating) type(value);
        });
        valueArea.focusedProperty().addListener((obs, old, focused) -> typing = null);
        entrySection = EditorUi.section(text("entry"), keyLabel, keyField, keyHint, valueLabel, valueArea, detailLabel);
        selectionHint = EditorUi.hint(text("entry.none"));
        sidePanel.getChildren().addAll(selectionHint, entrySection);
        VBox.setMargin(selectionHint, new Insets(12, 14, 12, 14));

        // Checks
        checkSection = EditorUi.section(text("checks"), checkList);
        checkGroup.selectedToggleProperty().addListener((obs, old, toggle) -> {
            checkedKeys = toggle == null ? null : asKeys(toggle.getUserData());
            applyFilter();
        });
        checkDelay.setOnFinished(event -> check());

        GridPane info = EditorUi.fields();
        languageValue = EditorUi.addValue(info, text("language"));
        entriesValue = EditorUi.addValue(info, text("entries"));
        orderValue = EditorUi.addValue(info, text("order"));
        VBox infoSection = EditorUi.section(text("file"), info);
        infoSection.getStyleClass().add("last");
        sidePanel.getChildren().addAll(checkSection, infoSection);
        setSidePanelWidth(330);
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                find(false);
                event.consume();
            }
        });
        finishLayout();
        showEntry(-1);
    }

    private static TableColumn<DATEntry, String> column(String name,
                                                        Function<DATEntry, String> getter) {
        TableColumn<DATEntry, String> column = new TableColumn<>(name);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(getter.apply(cell.getValue())));
        column.setComparator(String.CASE_INSENSITIVE_ORDER);
        // Only the first line of a text, all rows have the same height
        column.setCellFactory(each -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.replace("\r", "").replace("\n", " ⏎ "));
            }
        });
        return column;
    }

    // ----------
    // Content --
    // ----------

    @Override
    public boolean canFind(boolean replace) {
        return !replace;
    }

    @Override
    public void find(boolean replace) {
        searchField.requestFocus();
        searchField.selectAll();
    }

    @Override
    protected DATFile read(byte[] data, String fileName) throws IOException {
        DATFile dat = DATFileParser.parse(data, fileName);
        backUp();
        return dat;
    }

    /**
     * Files of the open project were backed up when it was opened, all others are when they are opened.
     */
    private void backUp() {
        File source = getCurrentFile();
        DATLanguageCollection collection = Instance.getLanguageCollection();
        if (source == null || Instance.project == null || collection != null && collection.contains(source)) {
            return;
        }
        ProjectSettings settings = SettingsManager.getInstance().getProject(ProjectSettings.class);
        Backup.backupFiles(new File(System.getProperty("user.home"), "/.ue/Backup/DAT/"),
                settings.getInt(ProjectSettings.KEY_DAT_BACKUPS), source);
    }

    @Override
    protected void show(DATFile file) {
        this.file = file;
        String language = file.getLanguage();
        languageValue.setText(language.isEmpty() ? "–" : StringUtil.toTitleCase(language, " "));
        orderValue.setText(text(file.isSorted() ? "order.checksum" : "order.file"));
        EditorUi.setShown(upButton, !file.isSorted());
        EditorUi.setShown(downButton, !file.isSorted());
        updating = true;
        rows.setAll(file.getEntries());
        // The order of the checksums tells nothing, the order of the credits does
        table.getSortOrder().clear();
        if (file.isSorted()) {
            table.getSortOrder().add(keyColumn);
        }
        updating = false;
        showEntry(-1);
        updateCount();
        check();
    }

    @Override
    protected byte[] write() {
        return file.getBytes();
    }

    @Override
    public void save() {
        renameEntry();
        typing = null;
        super.save();
    }

    @Override
    protected void onSaved(File target) {
        if (Instance.getLanguageCollection() != null) {
            Instance.getLanguageCollection().update(target, file);
        }
    }

    @Override
    protected void navigate(EditorDestination<?> destination) {
        if (destination.is(String.class)) {
            int index = file.indexOf((String) destination.get());
            if (index >= 0) {
                select(index);
            }
        }
    }

    // --------
    // Table --
    // --------

    private int sourceIndex(int row) {
        return filtered.getSourceIndex(sorted.getSourceIndex(row));
    }

    private void applyFilter() {
        String search = searchField.getText().trim().toLowerCase(Locale.ROOT);
        Set<String> keys = checkedKeys;
        updating = true;
        pinned = null;
        filtered.setPredicate(search.isEmpty() && keys == null ? null : entry -> entry == pinned
                || (keys == null || keys.contains(entry.key()))
                && (search.isEmpty() || entry.key().toLowerCase(Locale.ROOT).contains(search)
                || entry.value().toLowerCase(Locale.ROOT).contains(search)));
        updating = false;
        updateCount();
        selectRow(current);
        if (table.getSelectionModel().getSelectedIndex() < 0) {
            showEntry(-1);
        }
    }

    private void updateCount() {
        countLabel.setText(filtered.size() == rows.size() ? text("entry_count", rows.size())
                : text("entry_count.filtered", filtered.size(), rows.size()));
        entriesValue.setText(String.valueOf(rows.size()));
    }

    /**
     * Selects an entry and scrolls to it. A search that hides it is removed.
     */
    private void select(int index) {
        if (index < 0 || index >= rows.size()) {
            showEntry(-1);
            return;
        }
        if (filtered.getViewIndex(index) < 0) {
            updating = true;
            searchField.clear();
            searchDelay.stop();
            checkGroup.selectToggle(null);
            applyFilter();
            updating = false;
        }
        selectRow(index);
        showEntry(index);
        int row = table.getSelectionModel().getSelectedIndex();
        table.scrollTo(Math.max(0, row - 5));
    }

    /**
     * Selects the row of an entry if it is visible, without changing the side panel.
     */
    private void selectRow(int index) {
        int view = index < 0 || index >= rows.size() ? -1 : filtered.getViewIndex(index);
        updating = true;
        table.getSelectionModel().clearSelection();
        if (view >= 0) {
            table.getSelectionModel().select(sorted.getViewIndex(view));
        }
        updating = false;
        updateActions();
    }

    private void updateActions() {
        int selected = table.getSelectionModel().getSelectedIndices().size();
        removeButton.setDisable(selected == 0);
        boolean movable = selected == 1 && filtered.size() == rows.size() && table.getSortOrder().isEmpty();
        upButton.setDisable(!movable || current <= 0);
        downButton.setDisable(!movable || current >= rows.size() - 1);
    }

    // ---------------
    // Side panel   --
    // ---------------

    private void showEntry(int index) {
        if (index != current) {
            renameEntry();
        }
        typing = null;
        current = index;
        boolean shown = index >= 0 && index < rows.size();
        EditorUi.setShown(entrySection, shown);
        EditorUi.setShown(selectionHint, !shown);
        if (shown) {
            DATEntry entry = rows.get(index);
            updating = true;
            keyField.setText(entry.key());
            if (!entry.value().equals(valueArea.getText())) {
                valueArea.setText(entry.value());
            }
            updating = false;
            EditorUi.setShown(keyHint, false);
            updateDetails();
        }
        updateActions();
    }

    private void updateDetails() {
        DATEntry entry = rows.get(current);
        detailLabel.setText(text("entry.details", entry.value().length(), entry.crc32()));
    }

    private void type(String value) {
        if (current < 0) {
            return;
        }
        // The text area normalises line endings
        String old = rows.get(current).value();
        if (old.equals(value)) {
            return;
        }
        if (typing == null) {
            typing = new TypingEdit(current, old);
            typing.after = value;
            setValue(current, value);
            pushEdit(typing);
        } else {
            typing.after = value;
            setValue(current, value);
        }
        updateDetails();
    }

    private void setValue(int index, String value) {
        file.editValue(index, value);
        updating = true;
        pinned = file.getEntries().get(index);
        rows.set(index, pinned);
        updating = false;
        selectRow(index);
        checkDelay.playFromStart();
    }

    private boolean checkKey(String key) {
        String problem = null;
        if (!DATFile.isValidKey(key)) {
            problem = text("key.invalid");
        } else if (current < 0 || !key.equals(rows.get(current).key())) {
            // The keys of credits are types of lines, which repeat
            problem = file.isSorted() && file.indexOf(key) >= 0 ? text("key.exists") : null;
        }
        keyHint.setText(problem);
        EditorUi.setShown(keyHint, problem != null);
        return problem == null;
    }

    private void renameEntry() {
        if (file == null || current < 0 || current >= rows.size()) {
            return;
        }
        DATEntry entry = rows.get(current);
        String key = keyField.getText().trim();
        if (key.equals(entry.key())) {
            return;
        }
        if (!checkKey(key)) {
            // An invalid name is dropped
            updating = true;
            keyField.setText(entry.key());
            updating = false;
            return;
        }
        int index = current;
        change(() -> {
            file.removeEntry(index);
            if (file.isSorted()) {
                return file.addEntry(key, entry.value());
            }
            file.addEntry(index, new DATEntry(key, entry.value()));
            return index;
        });
    }

    /** Takes over a text that was changed elsewhere, as an edit that can be undone. */
    @Override
    public void textChanged(String language, String key) {
        DATLanguageCollection collection = Instance.getLanguageCollection();
        if (file == null || collection == null || !language.equalsIgnoreCase(file.getLanguage())) return;
        String value = collection.getValue(language, key);
        int index = file.indexOf(key);
        if (value == null || index >= 0 && value.equals(file.getValue(index))) return;
        typing = null;
        change(() -> {
            if (index < 0) return file.addEntry(key, value);
            file.editValue(index, value);
            return index;
        });
    }

    // --------
    // Edits --
    // --------

    /** A change of the file that returns the index of the entry to select. */
    private interface Change {
        int apply();
    }

    private void change(Change change) {
        List<DATEntry> before = new ArrayList<>(file.getEntries());
        int selectedBefore = current;
        int selected = change.apply();
        List<DATEntry> after = new ArrayList<>(file.getEntries());
        restore(null, selected);
        pushEdit(Edit.of(() -> restore(before, selectedBefore), () -> restore(after, selected)));
    }

    private void restore(List<DATEntry> entries, int selected) {
        if (entries != null) {
            file.restore(entries);
        }
        updating = true;
        current = -1;
        rows.setAll(file.getEntries());
        updating = false;
        updateCount();
        if (selected >= 0) {
            select(Math.min(selected, rows.size() - 1));
        } else {
            showEntry(-1);
        }
        checkDelay.playFromStart();
    }

    private void addEntry() {
        if (file == null) {
            return;
        }
        // A free name next to the selected entry, to be changed in the side panel; credits have a line of the same type
        String base = current >= 0 ? rows.get(current).key() : "TEXT_NEW";
        String prefix = file.isSorted() ? base.replaceAll("_NEW(_\\d+)?$", "") + "_NEW" : base;
        String key = prefix;
        for (int i = 2; file.isSorted() && file.indexOf(key) >= 0; i++) {
            key = prefix + "_" + i;
        }
        String name = key;
        int position = current;
        change(() -> {
            if (file.isSorted() || position < 0) {
                return file.addEntry(name, "");
            }
            file.addEntry(position + 1, new DATEntry(name, ""));
            return position + 1;
        });
        keyField.requestFocus();
        keyField.selectAll();
    }

    private void removeEntries() {
        List<Integer> indices = table.getSelectionModel().getSelectedIndices().stream()
                .map(this::sourceIndex).sorted(Comparator.reverseOrder()).toList();
        if (indices.isEmpty()) {
            return;
        }
        int row = table.getSelectionModel().getSelectedIndices().stream().min(Integer::compare).orElse(0);
        change(() -> {
            indices.forEach(index -> file.removeEntry((int) index));
            return -1;
        });
        // Continue with the entry that is now at this place of the table
        if (!sorted.isEmpty()) {
            select(sourceIndex(Math.min(row, sorted.size() - 1)));
        }
        setStatus(text("entry.removed", indices.size()));
    }

    private void move(int direction) {
        int index = current;
        change(() -> {
            file.addEntry(index + direction, file.removeEntry(index));
            return index + direction;
        });
    }

    // ---------
    // Checks --
    // ---------

    private void check() {
        if (file == null) {
            return;
        }
        List<DATEntry> entries = new ArrayList<>(file.getEntries());
        // Credits have other keys than the texts of the game, and many of them are empty
        DATLanguageCollection collection = file.isSorted() ? Instance.getLanguageCollection() : null;
        String own = file.getLanguage();
        runQuietly(() -> findProblems(entries, collection, own), this::showFindings);
    }

    private static Findings findProblems(List<DATEntry> entries, DATLanguageCollection collection, String own) {
        Set<String> keys = new HashSet<>();
        Set<String> empty = new HashSet<>();
        Set<String> duplicates = new HashSet<>();
        for (DATEntry entry : entries) {
            if (!keys.add(entry.key())) {
                duplicates.add(entry.key());
            }
            if (entry.value().isBlank()) {
                empty.add(entry.key());
            }
        }
        Map<String, List<DATEntry>> missing = new LinkedHashMap<>();
        if (collection != null && !own.isEmpty() && collection.getDAT(own) != null) {
            for (String language : collection.getLanguages()) {
                Map<String, DATEntry> found = new HashMap<>();
                if (!language.equalsIgnoreCase(own)) {
                    for (DATEntry entry : new ArrayList<>(collection.getDAT(language).getEntries())) {
                        if (!keys.contains(entry.key())) {
                            found.putIfAbsent(entry.key(), entry);
                        }
                    }
                }
                if (!found.isEmpty()) {
                    missing.put(language, new ArrayList<>(found.values()));
                }
            }
        }
        return new Findings(empty, duplicates, missing);
    }

    private void showFindings(Findings findings) {
        Object selected = checkGroup.getSelectedToggle() == null ? null
                : ((ToggleButton) checkGroup.getSelectedToggle()).getId();
        checkList.getChildren().clear();
        checkGroup.getToggles().clear();
        if (file.isSorted() && !findings.empty().isEmpty()) {
            addCheck("empty", text("check.empty", findings.empty().size()), findings.empty());
        }
        if (file.isSorted() && !findings.duplicates().isEmpty()) {
            addCheck("duplicates", text("check.duplicates", findings.duplicates().size()), findings.duplicates());
        }
        findings.missing().forEach((language, entries) -> {
            Button add = EditorUi.actionButton("add", text("check.missing", entries.size(),
                    StringUtil.toTitleCase(language, " ")), () -> addMissing(entries));
            add.setTooltip(new Tooltip(text("check.missing.tooltip")));
            checkList.getChildren().add(add);
        });
        EditorUi.setShown(checkSection, !checkList.getChildren().isEmpty());
        for (var toggle : checkGroup.getToggles()) {
            if (((ToggleButton) toggle).getId().equals(selected)) {
                checkGroup.selectToggle(toggle);
            }
        }
    }

    private void addCheck(String id, String name, Set<String> keys) {
        ToggleButton button = new ToggleButton(name);
        button.setId(id);
        button.setGraphic(EditorUi.icon("alert", 16));
        button.setGraphicTextGap(8);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setUserData(keys);
        button.setToggleGroup(checkGroup);
        button.setTooltip(new Tooltip(text("check.show")));
        checkList.getChildren().add(button);
    }

    private static Set<String> asKeys(Object data) {
        Set<String> keys = new HashSet<>();
        for (Object key : (Collection<?>) data) {
            keys.add((String) key);
        }
        return keys;
    }

    /**
     * Adds entries of another language with their text, to be translated.
     */
    private void addMissing(List<DATEntry> entries) {
        change(() -> {
            for (DATEntry entry : entries) {
                file.addEntry(entry.key(), entry.value());
            }
            return file.indexOf(entries.getFirst().key());
        });
        setStatus(text("check.added", entries.size()));
    }

    @Override
    protected void release() {
        checkDelay.stop();
        searchDelay.stop();
    }
}
