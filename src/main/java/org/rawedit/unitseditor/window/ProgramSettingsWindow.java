package org.rawedit.unitseditor.window;

import org.rawedit.unitseditor.agent.AgentLock;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.DirectoryChooser;
import javafx.util.StringConverter;
import org.rawedit.ai.OllamaStatus;
import org.rawedit.ai.llm.LargeLanguageModels;
import org.rawedit.ai.llm.ModelProvider;
import org.rawedit.ai.llm.OllamaModel;
import org.rawedit.ai.llm.OpenAiModel;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.AgentHub;
import org.rawedit.unitseditor.agent.mcp.McpAccess;
import org.rawedit.unitseditor.docs.ProjectValidator;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.hardpoints.projectiles.ProjectileData;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.rawedit.unitseditor.components.Form.hint;
import static org.rawedit.unitseditor.components.Form.names;
import static org.rawedit.unitseditor.components.Form.page;
import static org.rawedit.unitseditor.components.Form.setShown;

/**
 * The settings of the program and of the open project, one page per topic.
 */
public class ProgramSettingsWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/program_settings_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/settings";
    public static final String TITLE = "Settings";

    /** The pages other parts of the program can open directly. */
    public enum Page {GENERAL, PROJECT, COPILOT, AGENTS, TERMINAL}

    private static final Logger log = Logger.getClientInstance();

    @FXML
    private VBox root;
    @FXML
    private ListView<Page> navigation;
    @FXML
    private ScrollPane content;
    @FXML
    private Label message;

    private final ProgramSettings settings = SettingsManager.getInstance().getGlobal();
    private final Map<Page, Node> pages = new LinkedHashMap<>();
    /** What to do when the settings are saved; every page adds its own. */
    private final List<Runnable> savers = new ArrayList<>();
    private Runnable onSettingsChanged = () -> {
    };
    private boolean reloadProject;

    @Override
    public void windowOpened() {
        super.windowOpened();
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 640, 460, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        stage.setTitle(text("title"));
        new IslandsTitleBar.Builder(root, stage).setTitle(text("title")).enableMaximize(false).install();

        pages.put(Page.GENERAL, general());
        if (Instance.project != null) pages.put(Page.PROJECT, project());
        pages.put(Page.COPILOT, AgentLock.lock(copilot()));
        pages.put(Page.AGENTS, AgentLock.lock(agents()));
        pages.put(Page.TERMINAL, AgentLock.lock(terminal()));
        navigation.getItems().addAll(pages.keySet());
        navigation.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Page page, boolean empty) {
                super.updateItem(page, empty);
                setText(empty ? null : text("page." + page.name().toLowerCase()));
            }
        });
        navigation.getSelectionModel().selectedItemProperty().addListener((obs, old, page) -> {
            content.setContent(pages.get(page));
            content.setVvalue(0);
        });
        navigation.getSelectionModel().selectFirst();
    }

    /**
     * @param onSaved called once the settings are changed
     */
    public static void open(Page page, Runnable onSaved) {
        ProgramSettingsWindow window = (ProgramSettingsWindow) new WindowBuilder()
                .setLayoutFile(LAYOUT)
                .setTitle(TITLE)
                .setResourceBundle(BUNDLE)
                .setCustomTitleBar(true)
                .setMinHeight(560).setMinWidth(760)
                .create();
        window.show(page);
        window.setOnSettingsChanged(onSaved);
    }

    public void show(Page page) {
        navigation.getSelectionModel().select(page);
    }

    public void setOnSettingsChanged(Runnable onSettingsChanged) {
        this.onSettingsChanged = onSettingsChanged;
    }

    @FXML
    private void onSave() {
        savers.forEach(Runnable::run);
        settings.save();
        String problem = AgentHub.applySettings();
        if (problem != null) {
            message.setText(text("agents.failed").formatted(problem));
            navigation.getSelectionModel().select(Page.AGENTS);
            return;
        }
        hideWindow();
        onSettingsChanged.run();
        if (reloadProject) Instance.loadResources();
    }

    @FXML
    private void onCancel() {
        hideWindow();
    }

    // --------
    // Pages --
    // --------

    private Node general() {
        ComboBox<Language> language = new ComboBox<>();
        language.getItems().addAll(Language.values());
        language.setValue(settings.getEnum(ProgramSettings.KEY_LANGUAGE, Language.class));

        String configured = settings.getString(ProgramSettings.KEY_EXECUTABLE_PATH);
        TextField game = new TextField(configured == null ? "" : configured);
        GameLocator.Installation detected = GameLocator.findInstallation();
        game.setPromptText(text("game.not_found"));
        Label state = hint("");
        state.textProperty().bind(Bindings.createStringBinding(() -> {
            if (game.getText().isBlank()) return detected == null ? text("game.missing") : text("game.detected");
            return GameLocator.installationAt(new File(game.getText())) == null ? text("game.wrong") : text("game.ok");
        }, game.textProperty()));
        savers.add(() -> {
            settings.set(ProgramSettings.KEY_LANGUAGE, language.getValue());
            String path = game.getText().isBlank() ? null : game.getText().trim();
            if (!java.util.Objects.equals(path, configured)) reloadProject = Instance.project != null;
            settings.set(ProgramSettings.KEY_EXECUTABLE_PATH, path);
        });
        return page(row("language", language, hint(text("language.hint"))),
                row("game", AgentLock.lock(withBrowse(game)), state));
    }

    private Node project() {
        ProjectSettings project = SettingsManager.getInstance().getProject(ProjectSettings.class);
        List<String> before = project.getList(ProjectSettings.KEY_BASE_MODS, String.class);
        ListView<String> mods = new ListView<>();
        mods.getItems().addAll(before);
        mods.setPrefHeight(120);
        ComboBox<GameLocator.InstalledMod> installed = new ComboBox<>();
        installed.setPromptText(text("mods.installed"));
        installed.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(installed, Priority.ALWAYS);
        installed.setConverter(new StringConverter<>() {
            @Override
            public String toString(GameLocator.InstalledMod mod) {
                return mod == null ? "" : mod.name();
            }

            @Override
            public GameLocator.InstalledMod fromString(String s) {
                return null;
            }
        });
        inBackground(GameLocator::findMods, found -> installed.getItems().addAll(found));
        installed.setOnAction(e -> {
            GameLocator.InstalledMod mod = installed.getValue();
            if (mod == null) return;
            String path = mod.folder().getPath();
            if (!mods.getItems().contains(path)) mods.getItems().add(path);
            Platform.runLater(() -> installed.setValue(null));
        });
        Button browse = new Button(text("browse"));
        browse.setOnAction(e -> {
            File folder = chooseFolder(null);
            if (folder != null && !mods.getItems().contains(folder.getPath())) mods.getItems().add(folder.getPath());
        });
        Button remove = new Button(text("remove"));
        remove.disableProperty().bind(mods.getSelectionModel().selectedItemProperty().isNull());
        remove.setOnAction(e -> mods.getItems().remove(mods.getSelectionModel().getSelectedItem()));

        boolean unlistedBefore = project.getBool(ProjectSettings.KEY_UNLISTED_ARCHIVES);
        CheckBox unlisted = new CheckBox(text("archives.unlisted"));
        unlisted.setSelected(unlistedBefore);
        CheckBox advanced = new CheckBox(text("advanced.enable"));
        advanced.setSelected(project.getBool(ProjectSettings.KEY_EAW_ADVANCED));
        ComboBox<GameType> edition = new ComboBox<>();
        edition.getItems().addAll(GameType.EaW, GameType.FoC);
        edition.setConverter(names(type -> text("edition." + type.name().toLowerCase())));
        edition.setValue(Instance.project.gameType());

        Map<String, CheckBox> checks = new LinkedHashMap<>();
        checks.put(ProjectSettings.KEY_CHECK_SYNTAX, new CheckBox(text("checks.syntax")));
        checks.put(ProjectSettings.KEY_CHECK_REFERENCES, new CheckBox(text("checks.references")));
        checks.put(ProjectSettings.KEY_CHECK_UNUSED_FILES, new CheckBox(text("checks.unused")));
        checks.put(ProjectSettings.KEY_CHECK_IN_BACKGROUND, new CheckBox(text("checks.background")));
        checks.forEach((key, box) -> box.setSelected(project.getBool(key)));

        ListView<String> projectiles = new ListView<>();
        projectiles.getItems().addAll(project.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class));
        projectiles.setPrefHeight(70);
        HBox.setHgrow(projectiles, Priority.ALWAYS);
        Button choose = new Button(text("choose"));
        choose.setMinWidth(Region.USE_PREF_SIZE);
        choose.setOnAction(e -> {
            ProjectileData data = Instance.getProjectileData();
            if (data == null || !data.changeFile()) return;
            Instance.loadProjectileData();
            projectiles.getItems().setAll(project.getList(ProjectSettings.KEY_PROJECTILE_FILES, String.class));
        });
        Spinner<Integer> dat = new Spinner<>(1, 1000, project.getInt(ProjectSettings.KEY_DAT_BACKUPS));
        Spinner<Integer> mtd = new Spinner<>(1, 1000, project.getInt(ProjectSettings.KEY_MTD_BACKUPS));
        savers.add(() -> {
            project.set(ProjectSettings.KEY_DAT_BACKUPS, dat.getValue());
            project.set(ProjectSettings.KEY_MTD_BACKUPS, mtd.getValue());
            project.save();
            if (checks.entrySet().stream().anyMatch(c -> project.getBool(c.getKey()) != c.getValue().isSelected())) {
                checks.forEach((key, box) -> project.set(key, box.isSelected()));
                project.save();
                ProjectValidator.reset();
            }
            if (edition.getValue() != Instance.project.gameType()) {
                Project.mark(Instance.project.path(), edition.getValue());
                Instance.project = Project.fromPath(Instance.project.path());
                reloadProject = true;
            }
            if (advanced.isSelected() != project.getBool(ProjectSettings.KEY_EAW_ADVANCED)) {
                project.set(ProjectSettings.KEY_EAW_ADVANCED, advanced.isSelected());
                project.save();
                ProjectValidator.reset();
            }
            List<String> now = new ArrayList<>(mods.getItems());
            if (now.equals(before) && unlisted.isSelected() == unlistedBefore) return;
            project.set(ProjectSettings.KEY_BASE_MODS, now);
            project.set(ProjectSettings.KEY_UNLISTED_ARCHIVES, unlisted.isSelected());
            project.save();
            reloadProject = true;
        });
        return page(row("edition", edition),
                row("mods", new VBox(6, mods, new HBox(6, installed, browse, remove)), hint(text("mods.hint"))),
                row("archives", unlisted, hint(text("archives.hint"))),
                row("advanced", advanced, hint(text("advanced.hint"))),
                row("checks", new VBox(6, checks.values().toArray(Node[]::new)), hint(text("checks.hint"))),
                row("projectiles", new HBox(6, projectiles, choose), hint(text("projectiles.hint"))),
                row("backups.dat", dat), row("backups.mtd", mtd, hint(text("backups.hint"))));
    }

    private Node copilot() {
        ComboBox<ModelProvider> provider = new ComboBox<>();
        provider.getItems().addAll(ModelProvider.OLLAMA, ModelProvider.LOCAL_AI, ModelProvider.EXTERNAL);
        provider.setConverter(names(p -> text("provider." + p.name().toLowerCase())));
        ComboBox<LargeLanguageModels> vendor = new ComboBox<>();
        vendor.getItems().addAll(LargeLanguageModels.CLAUDE, LargeLanguageModels.GEMINI, LargeLanguageModels.GPT);
        vendor.setConverter(names(v -> switch (v) {
            case CLAUDE -> "Claude (Anthropic)";
            case GEMINI -> "Gemini (Google)";
            case GPT -> "GPT (OpenAI)";
            case LOCAL -> "";
        }));
        LargeLanguageModels savedVendor = settings.getEnum(ProgramSettings.KEY_AI_MODEL, LargeLanguageModels.class);
        vendor.setValue(savedVendor == LargeLanguageModels.LOCAL ? LargeLanguageModels.CLAUDE : savedVendor);
        TextField url = new TextField(settings.getString(ProgramSettings.KEY_AI_PROVIDER_URL));
        PasswordField key = new PasswordField();
        key.setText(settings.getString(ProgramSettings.KEY_AI_API_KEY));
        ComboBox<String> model = new ComboBox<>();
        model.setEditable(true);
        model.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(model, Priority.ALWAYS);
        Label state = hint("");
        Button refresh = new Button(text("model.load"));

        VBox urlRow = row("url", url);
        VBox vendorRow = row("vendor", vendor);
        VBox keyRow = row("key", key, hint(text("key.hint")));
        Runnable load = () -> {
            ModelProvider p = provider.getValue();
            LargeLanguageModels v = vendor.getValue();
            String address = url.getText(), secret = key.getText();
            state.setText(text("model.loading"));
            inBackground(() -> {
                try {
                    return switch (p) {
                        case OLLAMA -> {
                            if (!OllamaStatus.isRunning(address)) OllamaStatus.start();
                            yield OllamaModel.installedModels(address);
                        }
                        case LOCAL_AI -> OpenAiModel.models(address, secret);
                        case EXTERNAL -> v.getSubModels();
                    };
                } catch (IOException e) {
                    log.warning("Models could not be listed: " + e.getMessage());
                    return List.<String>of();
                }
            }, models -> {
                if (provider.getValue() != p || vendor.getValue() != v) return;
                String current = model.getEditor().getText();
                model.getItems().setAll(models);
                if (current.isBlank() && !models.isEmpty()) current = recommended(models);
                model.getEditor().setText(current);
                model.setValue(current);
                state.setText(p == ModelProvider.EXTERNAL ? "" : models.isEmpty()
                        ? text("model.none." + p.name().toLowerCase()) : text("model.found").formatted(models.size()));
            });
        };
        refresh.setOnAction(e -> load.run());
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        provider.valueProperty().addListener((obs, old, p) -> {
            boolean external = p == ModelProvider.EXTERNAL;
            setShown(urlRow, !external);
            setShown(vendorRow, external);
            setShown(keyRow, p != ModelProvider.OLLAMA);
            url.setPromptText(p == ModelProvider.OLLAMA ? OllamaModel.DEFAULT_URL : OpenAiModel.LOCAL_URL);
            if (old != null) {
                url.clear();
                model.getEditor().clear();
            }
            load.run();
        });
        vendor.valueProperty().addListener((obs, old, v) -> {
            model.getEditor().clear();
            load.run();
        });
        model.getEditor().setText(settings.getString(ProgramSettings.KEY_AI_MODEL_VARIANT));
        provider.setValue(settings.getEnum(ProgramSettings.KEY_AI_PROVIDER, ModelProvider.class));

        ComboBox<Integer> context = new ComboBox<>();
        context.getItems().addAll(8192, 16384, 32768, 65536);
        int size = settings.getInt(ProgramSettings.KEY_AI_CONTEXT_SIZE);
        if (!context.getItems().contains(size)) context.getItems().add(size);
        context.setValue(size);
        Spinner<Integer> steps = new Spinner<>(3, 40, settings.getInt(ProgramSettings.KEY_AI_MAX_TOOL_CALLS));
        steps.setEditable(true);
        CheckBox approve = new CheckBox(text("approve"));
        approve.setSelected(settings.getBool(ProgramSettings.KEY_AI_APPROVE_EDITS));
        savers.add(() -> {
            settings.set(ProgramSettings.KEY_AI_PROVIDER, provider.getValue().toString());
            settings.set(ProgramSettings.KEY_AI_PROVIDER_URL, url.getText().trim());
            settings.set(ProgramSettings.KEY_AI_API_KEY, key.getText().trim());
            settings.set(ProgramSettings.KEY_AI_MODEL, provider.getValue() == ModelProvider.EXTERNAL
                    ? vendor.getValue() : LargeLanguageModels.LOCAL);
            settings.set(ProgramSettings.KEY_AI_MODEL_VARIANT, model.getEditor().getText().trim());
            settings.set(ProgramSettings.KEY_AI_CONTEXT_SIZE, context.getValue());
            settings.set(ProgramSettings.KEY_AI_MAX_TOOL_CALLS, steps.getValue());
            settings.set(ProgramSettings.KEY_AI_APPROVE_EDITS, approve.isSelected());
        });
        CheckBox enabled = new CheckBox(text("copilot.enable"));
        enabled.setSelected(settings.getBool(ProgramSettings.KEY_ENABLE_AI));
        savers.add(() -> settings.set(ProgramSettings.KEY_ENABLE_AI, enabled.isSelected()));
        return page(row("page.copilot", enabled), row("provider", provider, hint(text("provider.hint"))), urlRow, vendorRow, keyRow,
                row("model", new HBox(6, model, refresh), state),
                row("context", context, hint(text("context.hint"))),
                row("steps", steps, hint(text("steps.hint"))),
                row("approval", approve, hint(text("approve.hint"))));
    }

    /** What worked best in tests among the models that fit on an ordinary graphics card. */
    private static String recommended(List<String> models) {
        for (String good : List.of("gemma4:e4b", "qwen3:8b", "llama3.1:8b")) {
            for (String model : models) if (model.startsWith(good)) return model;
        }
        return models.getFirst();
    }

    private Node agents() {
        CheckBox enabled = new CheckBox(text("agents.enable"));
        enabled.setSelected(settings.getBool(ProgramSettings.KEY_AGENT_SERVER));
        Spinner<Integer> port = new Spinner<>(1024, 65535, settings.getInt(ProgramSettings.KEY_AGENT_SERVER_PORT));
        port.setEditable(true);
        TextArea claude = snippet(4);
        TextArea json = snippet(11);
        Runnable update = () -> {
            try {
                McpAccess access = McpAccess.forPort(port.getValue());
                claude.setText(access.claudeCommand());
                json.setText(access.json());
            } catch (IOException e) {
                log.error(e);
                message.setText(e.getMessage());
            }
        };
        VBox how = new VBox(18, row("agents.claude", withCopy(claude), hint(text("agents.claude.hint"))),
                row("agents.json", withCopy(json), hint(text("agents.json.hint"))));
        // The secret is only created once somebody wants to use it
        enabled.selectedProperty().addListener((obs, old, on) -> {
            setShown(how, on);
            if (on) update.run();
        });
        port.valueProperty().addListener((obs, old, value) -> {
            if (enabled.isSelected()) update.run();
        });
        setShown(how, enabled.isSelected());
        if (enabled.isSelected()) update.run();
        savers.add(() -> {
            settings.set(ProgramSettings.KEY_AGENT_SERVER, enabled.isSelected());
            settings.set(ProgramSettings.KEY_AGENT_SERVER_PORT, port.getValue());
        });
        return page(row("agents", enabled, hint(text("agents.hint"))), row("agents.port", port), how);
    }

    private Node terminal() {
        String saved = settings.getString(ProgramSettings.KEY_TERMINAL_SHELL_PATH);
        TextField shell = new TextField(saved == null ? "" : saved);
        shell.setPromptText(text("shell.default"));
        ComboBox<String> font = new ComboBox<>();
        font.getItems().addAll(Font.getFamilies());
        font.setValue(settings.getString(ProgramSettings.KEY_TERMINAL_FONT_FAMILY));
        font.setPromptText(text("font.default"));
        Spinner<Integer> size = new Spinner<>(8, 32, settings.getInt(ProgramSettings.KEY_TERMINAL_FONT_SIZE));
        savers.add(() -> {
            settings.set(ProgramSettings.KEY_TERMINAL_SHELL_PATH, shell.getText().isBlank() ? null : shell.getText());
            settings.set(ProgramSettings.KEY_TERMINAL_FONT_FAMILY, font.getValue());
            settings.set(ProgramSettings.KEY_TERMINAL_FONT_SIZE, size.getValue());
        });
        return page(row("shell", shell), row("font", font), row("font_size", size));
    }

    // -----------
    // Building --
    // -----------

    private String text(String key) {
        return bundle.getString(key);
    }

    private VBox row(String key, Node control, Node... below) {
        return org.rawedit.unitseditor.components.Form.row(text(key), control, below);
    }

    private static TextArea snippet(int rows) {
        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(rows);
        area.getStyleClass().add("settings-snippet");
        HBox.setHgrow(area, Priority.ALWAYS);
        return area;
    }

    private Node withCopy(TextArea area) {
        Button copy = new Button(text("copy"));
        copy.setMinWidth(Region.USE_PREF_SIZE);
        copy.setOnAction(e -> {
            ClipboardContent clip = new ClipboardContent();
            clip.putString(area.getText());
            Clipboard.getSystemClipboard().setContent(clip);
        });
        return new HBox(6, area, copy);
    }

    private Node withBrowse(TextField field) {
        HBox.setHgrow(field, Priority.ALWAYS);
        Button browse = new Button(text("browse"));
        browse.setOnAction(e -> {
            File folder = chooseFolder(field.getText());
            if (folder != null) field.setText(folder.getPath());
        });
        HBox box = new HBox(6, field, browse);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private File chooseFolder(String start) {
        DirectoryChooser chooser = new DirectoryChooser();
        if (start != null && new File(start).isDirectory()) chooser.setInitialDirectory(new File(start));
        return chooser.showDialog(stage);
    }

    private static <T> void inBackground(Supplier<T> work, java.util.function.Consumer<T> done) {
        Thread thread = new Thread(() -> {
            T result = work.get();
            Platform.runLater(() -> done.accept(result));
        }, "Settings");
        thread.setDaemon(true);
        thread.start();
    }
}
