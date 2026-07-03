package org.rawedit.unitseditor.window;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.rawedit.ai.OllamaStatus;
import org.rawedit.ai.llm.LargeLanguageModels;
import org.rawedit.ai.llm.ModelProvider;
import org.rawedit.ai.llm.model.Ollama;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

public class ProgramSettingsWindow extends BaseWindow {

    private static final Logger log = Logger.getClientInstance();

    public static final String LAYOUT = "org/rawedit/unitseditor/window/program_settings_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/project_settings";
    public static final String TITLE = "Settings";

    @FXML
    private VBox root;

    @FXML
    private VBox buttonContainer;

    @FXML
    private VBox general;
    @FXML
    private VBox tools;
    @FXML
    private VBox terminal;
    @FXML
    private VBox ai;

    @FXML
    private Label pageTitle;
    // General Settings
    @FXML
    private ComboBox<Language> language;
    @FXML
    private ComboBox<String> vendorSelection;
    @FXML
    private HBox executableContainer;
    @FXML
    private TextField executablePath;
    // Tools Settings
    @FXML
    private CheckBox useParticleEditor;
    @FXML
    private CheckBox useMapEditor;
    // Terminal Settings
    @FXML
    private TextField terminalShellPath;
    @FXML
    private ComboBox<String> terminalFontFamily;
    @FXML
    private Spinner<Integer> terminalFontSize;
    // AI Settings
    @FXML
    private CheckBox enableAssistant;
    @FXML
    private ComboBox<String> aiProvider;
    @FXML
    private TextField aiApiUrl;
    @FXML
    private TextField aiApiKey;
    @FXML
    private ComboBox<String> aiModel;

    private Runnable onSettingsChanged;
    private boolean saved = false;

    private final SettingsManager settingsManager = SettingsManager.getInstance();
    private final ProgramSettings programSettings = settingsManager.getGlobal();

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Setup resize handler and title bar
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 600, 460, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        new IslandsTitleBar.Builder(root, stage)
                .setTitle(TITLE)
                .enableMaximize(false)
                .install();
        // Load settings and Display them
        initUi();

        setOnCloseEvent(evt -> {
            if (onSettingsChanged != null && saved) onSettingsChanged.run();
        });
    }

    private void initUi() {
        selectGeneral(null);
        // Language
        language.getItems().clear();
        language.getItems().addAll(Language.values());
        Language lang = programSettings.getEnum(ProgramSettings.KEY_LANGUAGE, Language.class);
        language.setValue(lang);
        // Vendor and Executable
        String exePath = programSettings.getString(ProgramSettings.KEY_EXECUTABLE_PATH);
        if (exePath != null)
            executablePath.setText(exePath);
        int vendor = programSettings.getInt(ProgramSettings.KEY_GAME_VENDOR);
        executableContainer.setVisible(vendor == 1); // Standalone requires executable
        vendorSelection.getSelectionModel().select(vendor);
        vendorSelection.getSelectionModel().selectedIndexProperty().addListener((obs, oldVal, newVal) -> {
            executableContainer.setVisible(newVal.intValue() == 1);
        });
        // Tools
        Map<String, Boolean> map = programSettings.getMap(ProgramSettings.KEY_EXTERNAL_TOOLS, String.class,
                Boolean.class);
        boolean particleEditor = map.get(ProgramSettings.KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR);
        boolean mapEditor = map.get(ProgramSettings.KEY_EXTERNAL_TOOLS_MAP_EDITOR);
        useParticleEditor.setSelected(particleEditor);
        useMapEditor.setSelected(mapEditor);
        String shellPath = programSettings.getString(ProgramSettings.KEY_TERMINAL_SHELL_PATH);
        if (shellPath != null) terminalShellPath.setText(shellPath);
        terminalFontFamily.getItems().addAll(Font.getFamilies());
        String fontFamily = programSettings.getString(ProgramSettings.KEY_TERMINAL_FONT_FAMILY);
        if (fontFamily != null) terminalFontFamily.setValue(fontFamily);
        terminalFontSize.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(8, 32,
                programSettings.getInt(ProgramSettings.KEY_TERMINAL_FONT_SIZE)));
        // AI
        boolean enableAI = programSettings.getBool(ProgramSettings.KEY_ENABLE_AI);
        enableAssistant.setSelected(enableAI);
        aiProvider.getItems().addAll(Arrays.stream(ModelProvider.values())
                .map(e -> bundle.getString(e.toStringLocalized())).toList());
        // AI Provider
        ModelProvider provider = programSettings.getEnum(ProgramSettings.KEY_AI_PROVIDER, ModelProvider.class);
        aiProvider.getSelectionModel().selectedIndexProperty().addListener((obs, oldVal, newVal) -> {
            refreshSettings();
        });
        aiProvider.getSelectionModel().select(Arrays.asList(ModelProvider.values()).indexOf(provider));
        // AI Api Url & Key
        aiApiUrl.setText(programSettings.getString(ProgramSettings.KEY_AI_PROVIDER_URL));
        if (aiApiUrl.getText().isEmpty()) {
            aiApiUrl.setText(switch (provider) {
                case OLLAMA -> Ollama.DEFAULT_URL;
                default -> "";
            });
        }
        aiApiKey.setText(programSettings.getString(ProgramSettings.KEY_AI_API_KEY));
        // Select Model
        if (provider == ModelProvider.EXTERNAL) {
            LargeLanguageModels llm = programSettings.getEnum(ProgramSettings.KEY_AI_MODEL, LargeLanguageModels.class);
            String variant = programSettings.getString(ProgramSettings.KEY_AI_MODEL_VARIANT);
            String modelSelection = llm + ": " + variant;
            aiModel.getSelectionModel().select(modelSelection);
        } else {
            String modelSelection = programSettings.getString(ProgramSettings.KEY_AI_MODEL_VARIANT);
            aiModel.getSelectionModel().select(modelSelection);
        }
    }

    private void refreshSettings() {
        ModelProvider provider = ModelProvider.values()[aiProvider.getSelectionModel().getSelectedIndex()];
        aiApiUrl.setText(programSettings.getString(ProgramSettings.KEY_AI_PROVIDER_URL));
        if (aiApiUrl.getText().isEmpty()) {
            aiApiUrl.setText(switch (provider) {
                case OLLAMA -> Ollama.DEFAULT_URL;
                default -> "";
            });
        }
        aiModel.getItems().clear();
        if (provider == ModelProvider.EXTERNAL) {
            aiApiUrl.getParent().setVisible(false);
            aiApiUrl.getParent().setManaged(false);
            aiApiKey.getParent().setVisible(true);
            aiApiKey.getParent().setManaged(true);
            for (LargeLanguageModels llm : LargeLanguageModels.values()) {
                aiModel.getItems().addAll(llm.getSubModels().stream().map(s -> llm + ": " + s).toList());
            }
        } else if (provider == ModelProvider.OLLAMA) {
            aiApiUrl.getParent().setVisible(true);
            aiApiUrl.getParent().setManaged(true);
            aiApiKey.getParent().setVisible(false);
            aiApiKey.getParent().setManaged(false);
            initOllama();
        } else if (provider == ModelProvider.LOCAL_AI) {
            // TODO: Add LocalAI Integration
        }
        if (!aiModel.getItems().isEmpty()) aiModel.getSelectionModel().select(0);
    }

    private void initOllama() {
        boolean ollamaFound = OllamaStatus.start();
        if (!ollamaFound) {
            new DialogBuilder()
                    .setAlertType(Alert.AlertType.ERROR)
                    .setTitle("Ollama not installed")
                    .setHeaderText("Ollama could not be found on your system")
                    .setContentText("It seems that Ollama is not installed. " +
                            "Please install it and make sure it's accessible from your system PATH.")
                    .build().showAndWait();
        } else {
            Ollama ollama = new Ollama.Builder().build();
            try {
                aiModel.getItems().addAll(ollama.getAvailableModels());
            } catch (IOException e) {
                log.error(e);
                new DialogBuilder()
                        .setAlertType(Alert.AlertType.ERROR)
                        .setTitle("Connection Failure")
                        .setHeaderText("Failed to connect to Ollama API")
                        .setContentText(
                                "Ollama at %s did not answer. Check if Ollama is running and the URL is correct."
                                        .formatted(aiApiUrl.getText()))
                        .build().showAndWait();
            }
        }
    }

    private void deselectButtons(ToggleButton except) {
        for (Node n : buttonContainer.getChildren()) {
            if (n instanceof ToggleButton tb && tb != except) {
                tb.setSelected(false);
            }
        }
        except.setSelected(true);
    }

    // ------------
    // Fx Events --
    // ------------

    @FXML
    private void selectGeneral(ActionEvent actionEvent) {
        general.setVisible(true);
        general.setManaged(true);
        tools.setVisible(false);
        tools.setManaged(false);
        terminal.setVisible(false);
        terminal.setManaged(false);
        ai.setVisible(false);
        ai.setManaged(false);
        pageTitle.setText("General");
        if (actionEvent != null) deselectButtons((ToggleButton) actionEvent.getSource());
    }

    @FXML
    private void selectTools(ActionEvent actionEvent) {
        general.setVisible(false);
        general.setManaged(false);
        tools.setVisible(true);
        tools.setManaged(true);
        terminal.setVisible(false);
        terminal.setManaged(false);
        ai.setVisible(false);
        ai.setManaged(false);
        pageTitle.setText("Tools");
        if (actionEvent != null) deselectButtons((ToggleButton) actionEvent.getSource());
    }

    @FXML
    private void selectTerminal(ActionEvent actionEvent) {
        general.setVisible(false);
        general.setManaged(false);
        tools.setVisible(false);
        tools.setManaged(false);
        terminal.setVisible(true);
        terminal.setManaged(true);
        ai.setVisible(false);
        ai.setManaged(false);
        pageTitle.setText(bundle.getString("terminal.settings_tab"));
        if (actionEvent != null) deselectButtons((ToggleButton) actionEvent.getSource());
    }

    @FXML
    private void selectAI(ActionEvent actionEvent) {
        general.setVisible(false);
        general.setManaged(false);
        tools.setVisible(false);
        tools.setManaged(false);
        terminal.setVisible(false);
        terminal.setManaged(false);
        ai.setVisible(true);
        ai.setManaged(true);
        pageTitle.setText("Assistant");
        if (actionEvent != null) deselectButtons((ToggleButton) actionEvent.getSource());
    }

    @FXML
    private void selectExecutable(ActionEvent actionEvent) {

    }

    @FXML
    private void onApplyAndClose(ActionEvent actionEvent) {
        onApply(actionEvent);
        hideWindow();
        if (onSettingsChanged != null) onSettingsChanged.run();
    }

    @FXML
    private void onApply(ActionEvent actionEvent) {
        ProgramSettings settings = settingsManager.getGlobal();
        // General
        settings.set(ProgramSettings.KEY_LANGUAGE, language.getValue());
        settings.set(ProgramSettings.KEY_GAME_VENDOR, vendorSelection.getSelectionModel().getSelectedIndex());
        settings.set(ProgramSettings.KEY_EXECUTABLE_PATH, executablePath.getText());
        // Tools
        Map<String, Boolean> tools = settings.getMap(ProgramSettings.KEY_EXTERNAL_TOOLS, String.class,
                Boolean.class);
        tools.put(ProgramSettings.KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR, useParticleEditor.isSelected());
        tools.put(ProgramSettings.KEY_EXTERNAL_TOOLS_MAP_EDITOR, useMapEditor.isSelected());
        settings.set(ProgramSettings.KEY_TERMINAL_SHELL_PATH, terminalShellPath.getText());
        settings.set(ProgramSettings.KEY_TERMINAL_FONT_FAMILY, terminalFontFamily.getValue());
        settings.set(ProgramSettings.KEY_TERMINAL_FONT_SIZE, terminalFontSize.getValue());
        // AI
        settings.set(ProgramSettings.KEY_ENABLE_AI, enableAssistant.isSelected());
        ModelProvider provider = ModelProvider.values()[aiProvider.getSelectionModel().getSelectedIndex()];
        settings.set(ProgramSettings.KEY_AI_PROVIDER, provider.toString());
        settings.set(ProgramSettings.KEY_AI_PROVIDER_URL, aiApiUrl.getText());
        settings.set(ProgramSettings.KEY_AI_API_KEY, aiApiKey.getText());
        String modelSelection = aiModel.getSelectionModel().getSelectedItem();
        if (provider == ModelProvider.EXTERNAL) {
            String[] modelParts = modelSelection.split(": ");
            LargeLanguageModels llm = LargeLanguageModels.valueOf(modelParts[0]);
            settings.set(ProgramSettings.KEY_AI_MODEL, llm);
            settings.set(ProgramSettings.KEY_AI_MODEL_VARIANT, modelParts[1]);
        } else {
            settings.set(ProgramSettings.KEY_AI_MODEL, LargeLanguageModels.LOCAL);
            settings.set(ProgramSettings.KEY_AI_MODEL_VARIANT, modelSelection);
        }

        settings.save();
        saved = true;

        // Refresh based on Settings
        if (settings.getBool(ProgramSettings.KEY_ENABLE_AI)) {
            Instance.loadKnowledgeBase();
        }
    }

    // ---------
    // Setter --
    // ---------

    public void setOnSettingsChanged(Runnable onSettingsChanged) {
        this.onSettingsChanged = onSettingsChanged;
    }
}
