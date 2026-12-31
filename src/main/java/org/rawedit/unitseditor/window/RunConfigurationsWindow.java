package org.rawedit.unitseditor.window;

import org.rawedit.unitseditor.agent.AgentLock;
import javafx.beans.value.ChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.IdentifierIndex;
import org.rawedit.unitseditor.launcher.EawAdvanced;
import org.rawedit.unitseditor.launcher.RunConfiguration;
import org.rawedit.unitseditor.launcher.RunConfiguration.Start;
import org.rawedit.unitseditor.launcher.RunConfiguration.Target;
import org.rawedit.unitseditor.launcher.RunConfigurations;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import static org.rawedit.unitseditor.components.Form.hint;
import static org.rawedit.unitseditor.components.Form.names;
import static org.rawedit.unitseditor.components.Form.page;
import static org.rawedit.unitseditor.components.Form.setShown;

/**
 * Edits the run configurations of the project. Takes the {@link RunConfigurations} as its argument.
 */
public class RunConfigurationsWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/run_configurations_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/run";
    public static final String TITLE = "Run Configurations";

    @FXML
    private VBox root;
    @FXML
    private ListView<RunConfiguration> list;
    @FXML
    private ScrollPane content;
    @FXML
    private Label message;
    @FXML
    private Button copy;
    @FXML
    private Button remove;

    private RunConfigurations configurations;
    private Runnable onSaved = () -> {
    };

    // The form
    private final TextField name = new TextField();
    private final ComboBox<Target> target = new ComboBox<>();
    private final Label targetHint = hint("");
    /** Which program is started is up to the user, not to agents. */
    private final TextField program = AgentLock.lock(new TextField());
    private final Label programHint = hint("");
    private final ComboBox<GameType> game = new ComboBox<>();
    private final ComboBox<Start> start = new ComboBox<>();
    private final Label startHint = hint("");
    private final ComboBox<String> map = new ComboBox<>();
    private final ComboBox<String> unit = new ComboBox<>();
    private final TextArea players = new TextArea();
    private final TextArea spawns = new TextArea();
    private final CheckBox skipIntro = new CheckBox();
    private final CheckBox fog = new CheckBox();
    private final CheckBox baseMods = new CheckBox();
    private final CheckBox saveFirst = new CheckBox();
    private final ComboBox<String> window = new ComboBox<>();
    private final TextField arguments = AgentLock.lock(new TextField());
    private Node programRow, startRow, mapRow, unitRow, playersRow, spawnsRow, windowRow, argumentsRow;
    /** Set while the form is filled, so that this does not count as a change by the user. */
    private boolean filling;

    @Override
    public void putArguments(Queue<Object> args) {
        super.putArguments(args);
        configurations = (RunConfigurations) args.poll();
    }

    public void setOnSaved(Runnable onSaved) {
        this.onSaved = onSaved;
    }

    @Override
    public void windowOpened() {
        super.windowOpened();
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 680, 460, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        stage.setTitle(text("title"));
        new IslandsTitleBar.Builder(root, stage).setTitle(text("title")).enableMaximize(false).install();

        content.setContent(form());
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(RunConfiguration run, boolean empty) {
                super.updateItem(run, empty);
                setText(empty || run == null ? null : run.name());
            }
        });
        list.getItems().addAll(configurations.all());
        list.getSelectionModel().selectedIndexProperty().addListener((obs, old, index) -> fill());
        // The last one stays: the play button needs something to start
        remove.disableProperty().bind(javafx.beans.binding.Bindings.size(list.getItems()).lessThan(2));
        list.getSelectionModel().select(configurations.selected());
    }

    // ----------
    // Buttons --
    // ----------

    @FXML
    private void onAdd() {
        add(RunConfiguration.of(freeName(text("new.name")), Target.EAW_ADVANCED, Instance.project.gameType(), Start.MENU));
        name.requestFocus();
        name.selectAll();
    }

    @FXML
    private void onCopy() {
        RunConfiguration selected = list.getSelectionModel().getSelectedItem();
        if (selected != null) add(selected.named(freeName(selected.name())));
    }

    private void add(RunConfiguration run) {
        list.getItems().add(run);
        list.getSelectionModel().selectLast();
    }

    @FXML
    private void onRemove() {
        int index = list.getSelectionModel().getSelectedIndex();
        if (index >= 0) list.getItems().remove(index);
    }

    @FXML
    private void onCancel() {
        hideWindow();
    }

    @FXML
    private void onSave() {
        List<String> names = list.getItems().stream().map(r -> r.name().toLowerCase()).toList();
        if (names.stream().anyMatch(String::isBlank) || names.stream().distinct().count() < names.size()) {
            message.setText(text("error.name"));
            return;
        }
        ProgramSettings settings = SettingsManager.getInstance().getGlobal();
        settings.set(ProgramSettings.KEY_EAW_ADVANCED_PATH, program.getText().isBlank() ? null : program.getText().trim());
        settings.save();
        configurations.replace(new ArrayList<>(list.getItems()));
        RunConfiguration selected = list.getSelectionModel().getSelectedItem();
        if (selected != null) configurations.select(selected.name());
        hideWindow();
        onSaved.run();
    }

    private String freeName(String wanted) {
        String result = wanted;
        for (int i = 2; ; i++) {
            String candidate = result;
            if (list.getItems().stream().noneMatch(r -> r.name().equalsIgnoreCase(candidate))) return candidate;
            result = wanted + " " + i;
        }
    }

    // -------
    // Form --
    // -------

    private Node form() {
        target.getItems().addAll(Target.values());
        target.setConverter(names(t -> text("target." + t.name().toLowerCase())));
        game.getItems().addAll(GameType.EaW, GameType.FoC);
        game.setConverter(names(g -> g == GameType.FoC ? "Forces of Corruption" : "Empire at War"));
        start.getItems().addAll(Start.values());
        start.setConverter(names(s -> text("start." + s.name().toLowerCase())));
        map.setEditable(true);
        map.setPromptText(text("map.default"));
        map.setMaxWidth(Double.MAX_VALUE);
        unit.setEditable(true);
        unit.setPromptText(text("unit.default"));
        unit.setMaxWidth(Double.MAX_VALUE);
        window.setEditable(true);
        window.setPromptText(text("window.default"));
        window.getItems().addAll("", "1280x720", "1600x900", "1920x1080", "2560x1440");
        players.setPrefRowCount(3);
        spawns.setPrefRowCount(3);
        skipIntro.setText(text("option.intro"));
        fog.setText(text("option.fog"));
        baseMods.setText(text("option.base"));
        saveFirst.setText(text("option.save"));
        String configured = SettingsManager.getInstance().getGlobal().getString(ProgramSettings.KEY_EAW_ADVANCED_PATH);
        program.setText(configured == null ? "" : configured);
        fillMaps();
        fillUnits();

        HBox.setHgrow(program, Priority.ALWAYS);
        Button browse = new Button(text("browse"));
        browse.setOnAction(e -> {
            File chosen = new FileChooser().showOpenDialog(stage);
            if (chosen != null) program.setText(chosen.getPath());
        });
        programRow = row("program", new HBox(6, program, browse), programHint, hint(text("program.hint")));
        startRow = row("start", start, startHint);
        mapRow = row("map", map);
        unitRow = row("unit", unit);
        playersRow = row("players", players, hint(text("players.hint")));
        spawnsRow = row("spawns", spawns, hint(text("spawns.hint")));
        windowRow = row("window", window);
        argumentsRow = row("arguments", arguments);

        ChangeListener<Object> changed = (obs, old, value) -> store();
        for (var property : List.of(name.textProperty(), target.valueProperty(), game.valueProperty(),
                start.valueProperty(), map.getEditor().textProperty(), unit.getEditor().textProperty(),
                players.textProperty(), spawns.textProperty(), skipIntro.selectedProperty(), fog.selectedProperty(),
                baseMods.selectedProperty(), saveFirst.selectedProperty(), window.getEditor().textProperty(),
                arguments.textProperty())) {
            property.addListener(changed);
        }
        program.textProperty().addListener((obs, old, value) -> arrange());
        return page(row("name", name), row("target", target, targetHint), programRow, row("game", game), startRow,
                mapRow, unitRow, playersRow, spawnsRow,
                row("options", new VBox(8, saveFirst, baseMods, skipIntro, fog)), windowRow, argumentsRow);
    }

    private VBox row(String key, Node control, Node... below) {
        return org.rawedit.unitseditor.components.Form.row(text(key), control, below);
    }

    private void fillMaps() {
        if (Instance.getResources() == null) return;
        map.getItems().setAll(Instance.getResources().list("Data/Art/Maps", "ted").stream()
                .map(l -> new File(l.path()).getName().replaceFirst("(?i)\\.ted$", "")).sorted(String.CASE_INSENSITIVE_ORDER)
                .distinct().toList());
    }

    private void fillUnits() {
        IdentifierIndex index = Instance.getIdentifiers();
        if (index == null) return;
        unit.getItems().setAll(index.all(IdentifierIndex.Kind.UNIT).keySet().stream()
                .sorted(String.CASE_INSENSITIVE_ORDER).toList());
    }

    /** Shows the selected configuration in the form. */
    private void fill() {
        RunConfiguration run = list.getSelectionModel().getSelectedItem();
        content.setDisable(run == null);
        copy.setDisable(run == null);
        if (run == null || filling) return;
        filling = true;
        name.setText(run.name());
        target.setValue(run.target());
        game.setValue(run.game());
        start.setValue(run.start());
        map.getEditor().setText(run.map());
        unit.getEditor().setText(run.unit());
        players.setText(String.join("\n", run.players()));
        spawns.setText(String.join("\n", run.spawns()));
        skipIntro.setSelected(run.skipIntro());
        fog.setSelected(run.fog());
        baseMods.setSelected(run.baseMods());
        saveFirst.setSelected(run.saveFirst());
        window.getEditor().setText(run.window());
        arguments.setText(run.arguments());
        filling = false;
        arrange();
    }

    /** Takes the form over into the selected configuration. */
    private void store() {
        int index = list.getSelectionModel().getSelectedIndex();
        if (filling || index < 0) return;
        if (start.getValue() == Start.BATTLE && players.getText().isBlank()) {
            filling = true;
            players.setText(String.join("\n", RunConfiguration.of("", Target.EAW_ADVANCED, game.getValue(),
                    Start.BATTLE).players()));
            filling = false;
        }
        RunConfiguration run = new RunConfiguration(name.getText().strip(), target.getValue(), game.getValue(),
                baseMods.isSelected(), saveFirst.isSelected(), start.getValue(), map.getEditor().getText().strip(),
                lines(players), unit.getEditor().getText().strip(), lines(spawns), skipIntro.isSelected(),
                fog.isSelected(), window.getEditor().getText().strip(), arguments.getText().strip());
        filling = true;
        ObservableList<RunConfiguration> items = list.getItems();
        items.set(index, run);
        list.getSelectionModel().select(index);
        filling = false;
        message.setText("");
        arrange();
    }

    private static List<String> lines(TextArea area) {
        return area.getText().lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
    }

    /** Shows only what matters for the chosen program and start. */
    private void arrange() {
        boolean advanced = target.getValue() == Target.EAW_ADVANCED;
        Start first = start.getValue();
        boolean battle = advanced && first == Start.BATTLE;
        boolean sandbox = advanced && first == Start.SANDBOX;
        setShown(programRow, advanced);
        setShown(startRow, advanced);
        setShown(mapRow, battle || sandbox);
        setShown(unitRow, sandbox);
        setShown(playersRow, battle);
        setShown(spawnsRow, battle);
        setShown(skipIntro, advanced && first == Start.MENU);
        setShown(fog, battle);
        setShown(windowRow, advanced && first != Start.CHECK);
        setShown(argumentsRow, advanced);

        boolean hinted = first == Start.SANDBOX || first == Start.CHECK;
        setShown(startHint, hinted);
        if (hinted) startHint.setText(text("start." + first.name().toLowerCase() + ".hint"));
        setShown(targetHint, !advanced);
        if (!advanced && target.getValue() != null) {
            targetHint.setText(text(GameLocator.findInstallation() == null ? "target.missing"
                    : "target." + target.getValue().name().toLowerCase() + ".hint"));
        }
        if (program.getText().isBlank()) {
            File found = EawAdvanced.findInstalled();
            programHint.setText(found == null ? text("program.missing") : text("program.found").formatted(found));
        } else {
            File chosen = EawAdvanced.programAt(new File(program.getText().trim()));
            programHint.setText(chosen == null ? text("program.wrong") : text("program.found").formatted(chosen));
        }
    }

    private String text(String key) {
        return bundle.getString(key);
    }
}
