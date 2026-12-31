package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Orientation;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.cell.ComboBoxTableCell;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.CameraPathView;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.petroglyph.files.tec.TecFile;
import org.rawedit.unitseditor.petroglyph.files.tec.TecKey;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Editor for camera paths ({@code .tec}): a view of the path with playback, a table with the keys of one track and all
 * values of the selected key in the side panel.
 */
public class CameraPathEditor extends AssetEditor<TecFile> {

    private final CameraPathView view = new CameraPathView();
    private final TableView<TecKey> table = new TableView<>();
    private final Map<TecFile.Track, ToggleButton> trackButtons = new EnumMap<>(TecFile.Track.class);
    private final ToggleGroup trackGroup = new ToggleGroup();

    private final Button playButton;
    private final Slider timeSlider = new Slider();
    private final Label timeLabel = new Label();

    private final Button removeButton;
    private final Button duplicateButton;
    private final Button earlierButton;
    private final Button laterButton;
    private final VBox keyPanel = new VBox();
    private final Label infoDuration;
    private final Label infoKeys;

    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            advance(now);
        }
    };
    private long playStarted;
    private double playFrom;
    private boolean playing = false;

    private TecFile file;
    private TecFile.Track track = TecFile.Track.CAMERA;
    private boolean updating = false;

    public CameraPathEditor() {
        super("asset_editors", true);
        ToggleGroup projections = new ToggleGroup();
        for (CameraPathView.Projection projection : CameraPathView.Projection.values()) {
            String key = "camera.view." + projection.name().toLowerCase();
            ToggleButton button = EditorUi.textToggle(text(key), text(key + ".tooltip"));
            button.getStyleClass().add("tool-text");
            button.setToggleGroup(projections);
            button.setSelected(projection == CameraPathView.Projection.TOP);
            button.setOnAction(event -> {
                button.setSelected(true);
                view.setProjection(projection);
            });
            toolbar.getChildren().add(button);
        }
        toolbar.getChildren().add(EditorUi.iconButton("editor/fit", text("common.zoom_fit"), view::fit));

        // View with playback
        playButton = EditorUi.iconButton("editor/play", text("common.play"), this::togglePlayback);
        playButton.getStyleClass().add("play-button");
        timeLabel.getStyleClass().add("time-label");
        timeSlider.setFocusTraversable(false);
        HBox.setHgrow(timeSlider, Priority.ALWAYS);
        timeSlider.valueProperty().addListener((obs, old, time) -> {
            if (!updating) stop();
            view.setTime(time.doubleValue());
            timeLabel.setText(text("camera.time", EditorUi.formatTime(time.doubleValue() / TecFile.STEPS_PER_SECOND),
                    Math.round(time.doubleValue())));
        });
        HBox transport = new HBox(playButton, timeSlider, timeLabel);
        transport.getStyleClass().add("transport-bar");
        BorderPane viewPane = new BorderPane(view);
        viewPane.setBottom(transport);
        view.setNames(text("camera.track.camera"), text("camera.track.target"));
        view.setListener(new CameraPathView.Listener() {
            @Override
            public void keySelected(TecFile.Track selected, int index) {
                setTrack(selected);
                table.getSelectionModel().clearAndSelect(index);
                table.scrollTo(index);
            }

            @Override
            public void keyMoved(TecFile.Track moved, int index, double[] point) {
                TecKey key = file.keys(moved).get(index);
                change(() -> {
                    int id = key.getInt(TecKey.OBJECT) >= 0 && key.has(TecKey.OFFSET) ? TecKey.OFFSET : TecKey.POSITION;
                    for (int i = 0; i < 3; i++) {
                        key.setFloat(id, i, (float) point[i]);
                    }
                });
            }
        });

        // Tracks and keys
        HBox trackBar = new HBox();
        trackBar.getStyleClass().add("editor-toolbar");
        for (TecFile.Track each : TecFile.Track.values()) {
            ToggleButton button = EditorUi.textToggle("", text("camera.track." + each.name().toLowerCase() + ".tooltip"));
            button.getStyleClass().add("tool-text");
            button.setToggleGroup(trackGroup);
            button.setOnAction(event -> {
                button.setSelected(true);
                setTrack(each);
            });
            trackButtons.put(each, button);
            trackBar.getChildren().add(button);
        }
        removeButton = EditorUi.iconButton("delete", text("camera.remove_key"), this::removeKeys);
        duplicateButton = EditorUi.iconButton("content_copy", text("camera.duplicate_key"), this::duplicateKey);
        earlierButton = EditorUi.iconButton("keyboard_arrow_up", text("camera.move_up"), () -> swapKey(-1));
        laterButton = EditorUi.iconButton("keyboard_arrow_down", text("camera.move_down"), () -> swapKey(1));
        trackBar.getChildren().addAll(EditorUi.spacer(),
                EditorUi.iconButton("add", text("camera.add_key"), this::addKey),
                duplicateButton, removeButton, EditorUi.separator(), earlierButton, laterButton);
        table.setEditable(true);
        table.setPlaceholder(new Label(text("camera.no_keys")));
        table.getSelectionModel().selectedIndexProperty().addListener((obs, old, index) -> updateSelection());
        table.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.DELETE && table.getEditingCell() == null) {
                removeKeys();
                event.consume();
            }
        });
        BorderPane tablePane = new BorderPane(table);
        tablePane.setTop(trackBar);
        SplitPane split = new SplitPane(viewPane, tablePane);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.6);
        content.getChildren().add(split);

        GridPane info = EditorUi.fields();
        infoDuration = EditorUi.addValue(info, text("audio.length"));
        infoKeys = EditorUi.addValue(info, text("camera.keys"));
        sidePanel.getChildren().addAll(EditorUi.section(text("common.info"), info), keyPanel);
        finishLayout();
    }

    // ----------
    // Content --
    // ----------

    @Override
    protected TecFile read(byte[] data, String fileName) throws IOException {
        return TecFile.read(data);
    }

    @Override
    protected void show(TecFile file) {
        stop();
        this.file = file;
        int selected = table.getSelectionModel().getSelectedIndex();
        view.setFile(file);
        updating = true;
        timeSlider.setMax(Math.max(file.duration(), 1));
        updating = false;
        infoDuration.setText(text("camera.duration", EditorUi.formatTime((double) file.duration()
                / TecFile.STEPS_PER_SECOND), file.duration()));
        int count = 0;
        for (TecFile.Track each : TecFile.Track.values()) {
            int keys = file.keys(each).size();
            count += keys;
            String name = text("camera.track." + each.name().toLowerCase());
            trackButtons.get(each).setText(keys == 0 ? name : "%s (%d)".formatted(name, keys));
        }
        infoKeys.setText(String.valueOf(count));
        fillTable();
        table.getSelectionModel().select(Math.min(Math.max(selected, 0), table.getItems().size() - 1));
        updateSelection();
        timeLabel.setText(text("camera.time", EditorUi.formatTime(timeSlider.getValue() / TecFile.STEPS_PER_SECOND),
                Math.round(timeSlider.getValue())));
    }

    @Override
    protected byte[] write() {
        return file.write();
    }

    private void setTrack(TecFile.Track track) {
        if (this.track != track) {
            this.track = track;
            fillTable();
            table.getSelectionModel().select(0);
            updateSelection();
        }
        trackButtons.get(track).setSelected(true);
    }

    // --------
    // Table --
    // --------

    private void fillTable() {
        trackButtons.get(track).setSelected(true);
        table.getColumns().clear();
        addColumn(text("camera.field.time"), TecKey::time, (key, value) -> key.setInt(TecKey.TIME, value.intValue()));
        if (track != TecFile.Track.SHAKE) {
            TableColumn<TecKey, TecKey.Mode> mode = new TableColumn<>(text("camera.field.mode"));
            mode.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().mode()));
            mode.setCellFactory(ComboBoxTableCell.forTableColumn(modeConverter(), TecKey.Mode.values()));
            mode.setOnEditCommit(event -> {
                TecKey key = event.getRowValue();
                change(() -> key.setInt(TecKey.MODE, event.getNewValue().ordinal()));
            });
            mode.setSortable(false);
            mode.setMinWidth(100);
            mode.setPrefWidth(120);
            table.getColumns().add(mode);
        }
        if (track.isSpatial()) {
            addColumn(text("camera.field.object"), key -> key.getInt(TecKey.OBJECT),
                    (key, value) -> key.setInt(TecKey.OBJECT, value.intValue()));
            for (int id : new int[]{TecKey.OFFSET, TecKey.POSITION}) {
                TableColumn<TecKey, Object> group = new TableColumn<>(
                        text(id == TecKey.OFFSET ? "camera.field.offset" : "camera.field.position"));
                for (int i = 0; i < 3; i++) {
                    int component = i;
                    group.getColumns().add(column("XYZ".substring(i, i + 1), key -> key.getFloat(id, component),
                            (key, value) -> key.setFloat(id, component, value.floatValue())));
                }
                table.getColumns().add(group);
            }
        } else if (track == TecFile.Track.SHAKE) {
            addFloatColumn(text("camera.field.shake_a"), TecKey.SHAKE_A, 0);
            addFloatColumn(text("camera.field.shake_b"), TecKey.SHAKE_B, 0);
            addFloatColumn(text("camera.field.shake_c"), TecKey.SHAKE_C, 0);
            addFloatColumn(text("camera.field.shake_d"), TecKey.SHAKE_D, 0);
        } else {
            addFloatColumn(text("camera.field.value"), TecKey.VALUE, 0);
        }
        if (!track.isSpatial()) {
            addFloatColumn(text("camera.field.ease_out"), TecKey.EASE_OUT, 0);
            addFloatColumn(text("camera.field.ease_in"), TecKey.EASE_IN, 0);
        }
        table.getColumns().getFirst().setPrefWidth(110);
        // A constrained policy does not widen the columns inside of groups
        table.setColumnResizePolicy(track.isSpatial() ? TableView.UNCONSTRAINED_RESIZE_POLICY
                : TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setItems(FXCollections.observableArrayList(file.keys(track)));
    }

    private void addFloatColumn(String name, int id, int component) {
        addColumn(name, key -> key.getFloat(id, component),
                (key, value) -> key.setFloat(id, component, value.floatValue()));
    }

    private void addColumn(String name, Function<TecKey, Number> getter, BiConsumer<TecKey, Number> setter) {
        table.getColumns().add(column(name, getter, setter));
    }

    private TableColumn<TecKey, Number> column(String name, Function<TecKey, Number> getter,
                                               BiConsumer<TecKey, Number> setter) {
        TableColumn<TecKey, Number> column = new TableColumn<>(name);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(getter.apply(cell.getValue())));
        StringConverter<Number> converter = new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return value == null ? "" : format(value);
            }

            @Override
            public Number fromString(String string) {
                return parse(string);
            }
        };
        column.setCellFactory(each -> new TextFieldTableCell<>(converter) {
            @Override
            public void updateItem(Number value, boolean empty) {
                super.updateItem(value, empty);
                // Rounded, the exact value is shown when it is edited
                if (!empty && value instanceof Float && !isEditing()) {
                    setText(format((float) (Math.round(value.doubleValue() * 1000) / 1000.0)));
                }
            }

            @Override
            public void cancelEdit() {
                super.cancelEdit();
                updateItem(getItem(), isEmpty());
            }
        });
        column.setOnEditCommit(event -> {
            TecKey key = event.getRowValue();
            if (event.getNewValue() == null || event.getNewValue().equals(event.getOldValue())) {
                table.refresh();
            } else {
                change(() -> setter.accept(key, event.getNewValue()));
            }
        });
        column.setSortable(false);
        column.setMinWidth(62);
        column.setPrefWidth(92);
        return column;
    }

    private static String format(Number value) {
        if (value instanceof Integer) {
            return value.toString();
        }
        // The shortest text that is read back as the same float
        String text = value.toString();
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /**
     * Reads a number with point or comma, null if it is none.
     */
    private Number parse(String text) {
        try {
            return Float.parseFloat(text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            setStatus(text("common.invalid_number", text));
            return null;
        }
    }

    private StringConverter<TecKey.Mode> modeConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(TecKey.Mode mode) {
                return mode == null ? "" : text("camera.mode." + mode.name().toLowerCase());
            }

            @Override
            public TecKey.Mode fromString(String string) {
                return null;
            }
        };
    }

    // ---------------
    // Selected key --
    // ---------------

    private void updateSelection() {
        int index = table.getSelectionModel().getSelectedIndex();
        int count = table.getItems() == null ? 0 : table.getItems().size();
        removeButton.setDisable(index < 0);
        duplicateButton.setDisable(index < 0);
        earlierButton.setDisable(index <= 0);
        laterButton.setDisable(index < 0 || index >= count - 1);
        view.setSelection(track, index);
        keyPanel.getChildren().clear();
        if (index < 0 || index >= count) {
            return;
        }
        TecKey key = table.getItems().get(index);
        if (!playing) {
            updating = true;
            timeSlider.setValue(key.time());
            updating = false;
        }
        GridPane general = EditorUi.fields();
        addInt(general, "camera.field.time", key, TecKey.TIME);
        if (track != TecFile.Track.SHAKE) {
            ComboBox<TecKey.Mode> mode = new ComboBox<>(FXCollections.observableArrayList(TecKey.Mode.values()));
            mode.setConverter(modeConverter());
            mode.setValue(key.mode());
            mode.valueProperty().addListener((obs, old, value) ->
                    change(() -> key.setInt(TecKey.MODE, value.ordinal())));
            EditorUi.addField(general, text("camera.field.mode"), mode);
        }
        VBox keySection = EditorUi.section(text("camera.key", index + 1), general);
        keyPanel.getChildren().add(keySection);
        if (track.isSpatial()) {
            addInt(general, "camera.field.object", key, TecKey.OBJECT);
            boolean bound = key.getInt(TecKey.OBJECT) >= 0;
            keySection.getChildren().add(EditorUi.hint(text(bound ? "camera.bound" : "camera.unbound")));
            addVector("camera.field.offset", key, TecKey.OFFSET);
            addVector("camera.field.position", key, TecKey.POSITION);
        } else if (track == TecFile.Track.SHAKE) {
            addFloat(general, "camera.field.shake_a", key, TecKey.SHAKE_A);
            addFloat(general, "camera.field.shake_b", key, TecKey.SHAKE_B);
            addFloat(general, "camera.field.shake_c", key, TecKey.SHAKE_C);
            addFloat(general, "camera.field.shake_d", key, TecKey.SHAKE_D);
        } else {
            addFloat(general, "camera.field.value", key, TecKey.VALUE);
        }

        GridPane motion = EditorUi.fields();
        addFloat(motion, "camera.field.ease_out", key, TecKey.EASE_OUT);
        addFloat(motion, "camera.field.ease_in", key, TecKey.EASE_IN);
        if (track.isSpatial() && key.mode() == TecKey.Mode.SPLINE) {
            addFloat(motion, "camera.field.tension", key, TecKey.TENSION);
            addFloat(motion, "camera.field.continuity", key, TecKey.CONTINUITY);
            addFloat(motion, "camera.field.bias", key, TecKey.BIAS);
        }
        if (track.isSpatial() && key.mode() == TecKey.Mode.ORBIT) {
            addInt(motion, "camera.field.orbit_period", key, TecKey.ORBIT_PERIOD);
            CheckBox reverse = new CheckBox();
            reverse.setSelected(key.getBoolean(TecKey.ORBIT_REVERSE));
            reverse.selectedProperty().addListener((obs, old, value) ->
                    change(() -> key.setBoolean(TecKey.ORBIT_REVERSE, value)));
            EditorUi.addField(motion, text("camera.field.orbit_reverse"), reverse);
        }
        keyPanel.getChildren().add(EditorUi.section(text("camera.motion"), motion));
        if (track.isSpatial()) {
            addVector("camera.field.vector", key, TecKey.VECTOR);
        }
        keyPanel.getChildren().getLast().getStyleClass().add("last");
    }

    private void addVector(String name, TecKey key, int id) {
        TextField[] fields = new TextField[3];
        for (int i = 0; i < 3; i++) {
            int component = i;
            fields[i] = numberField(key.getFloat(id, i), value -> key.setFloat(id, component, value.floatValue()));
        }
        keyPanel.getChildren().add(EditorUi.section(text(name), EditorUi.row(fields)));
    }

    private void addInt(GridPane grid, String name, TecKey key, int id) {
        EditorUi.addField(grid, text(name), numberField(key.getInt(id), value -> key.setInt(id, value.intValue())));
    }

    private void addFloat(GridPane grid, String name, TecKey key, int id) {
        EditorUi.addField(grid, text(name),
                numberField(key.getFloat(id), value -> key.setFloat(id, 0, value.floatValue())));
    }

    /**
     * A field that changes the key on enter or when it loses the focus.
     */
    private TextField numberField(Number value, Consumer<Number> setter) {
        String original = format(value);
        TextField field = new TextField(original);
        boolean[] done = {false};
        Runnable commit = () -> {
            // The change rebuilds the panel, which takes the focus from this field once more
            if (done[0] || field.getText().equals(original)) return;
            Number number = parse(field.getText());
            if (number == null) {
                field.setText(original);
            } else {
                done[0] = true;
                change(() -> setter.accept(number));
            }
        };
        field.setOnAction(event -> commit.run());
        field.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) commit.run();
        });
        return field;
    }

    // --------
    // Edits --
    // --------

    /**
     * Makes a change, sorts the keys by time and records it for undo.
     */
    private void change(Runnable change) {
        change(change, null);
    }

    private void change(Runnable change, TecKey select) {
        TecKey selected = select != null ? select : table.getSelectionModel().getSelectedItem();
        TecFile before = file.copy();
        change.run();
        file.sortByTime(track);
        TecFile after = file.copy();
        int index = file.keys(track).indexOf(selected);
        show(file);
        table.getSelectionModel().clearAndSelect(Math.max(0, Math.min(index, table.getItems().size() - 1)));
        TecFile.Track edited = track;
        pushEdit(Edit.of(() -> restore(before, edited), () -> restore(after, edited)));
    }

    private void restore(TecFile version, TecFile.Track edited) {
        track = edited;
        show(version.copy());
    }

    private void addKey() {
        int time = (int) Math.round(timeSlider.getValue());
        List<TecKey> keys = file.keys(track);
        while (true) {
            int candidate = time;
            if (keys.stream().noneMatch(key -> key.time() == candidate)) break;
            // Not at the same time as another key: a second behind the last one
            time = keys.getLast().time() + TecFile.STEPS_PER_SECOND;
        }
        TecKey selected = table.getSelectionModel().getSelectedItem();
        TecKey key = selected != null ? selected.copy() : TecFile.createKey(track, time);
        key.setInt(TecKey.TIME, time);
        change(() -> keys.add(key), key);
    }

    private void duplicateKey() {
        TecKey selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        TecKey copy = selected.copy();
        copy.setInt(TecKey.TIME, selected.time() + 1);
        change(() -> file.keys(track).add(table.getSelectionModel().getSelectedIndex() + 1, copy), copy);
    }

    private void removeKeys() {
        List<TecKey> selected = new ArrayList<>(table.getSelectionModel().getSelectedItems());
        if (selected.isEmpty()) return;
        if (track == TecFile.Track.CAMERA && file.keys(track).size() == selected.size()) {
            setStatus(text("camera.last_key"));
            return;
        }
        change(() -> file.keys(track).removeAll(selected));
    }

    /**
     * Swaps the values of a key and its neighbour; both times stay.
     */
    private void swapKey(int direction) {
        List<TecKey> keys = file.keys(track);
        int index = table.getSelectionModel().getSelectedIndex();
        int other = index + direction;
        if (index < 0 || other < 0 || other >= keys.size()) return;
        TecKey first = keys.get(index);
        TecKey second = keys.get(other);
        change(() -> {
            int time = first.time();
            first.setInt(TecKey.TIME, second.time());
            second.setInt(TecKey.TIME, time);
            keys.set(index, second);
            keys.set(other, first);
        }, first);
    }

    // -----------
    // Playback --
    // -----------

    private void togglePlayback() {
        if (playing) {
            stop();
            return;
        }
        playFrom = timeSlider.getValue() >= file.duration() - 0.5 ? 0 : timeSlider.getValue();
        playStarted = System.nanoTime();
        playing = true;
        playButton.setGraphic(EditorUi.icon("editor/pause", 18));
        timer.start();
    }

    private void stop() {
        if (playing) {
            playing = false;
            timer.stop();
            playButton.setGraphic(EditorUi.icon("editor/play", 18));
        }
    }

    private void advance(long now) {
        double time = playFrom + Math.max(now - playStarted, 0) / 1e9 * TecFile.STEPS_PER_SECOND;
        updating = true;
        timeSlider.setValue(Math.min(time, file.duration()));
        updating = false;
        if (time >= file.duration()) {
            stop();
        }
    }

    @Override
    protected void release() {
        stop();
    }
}
