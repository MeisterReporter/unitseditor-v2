package org.rawedit.unitseditor.window;

import javafx.animation.FadeTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.beans.Observable;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Point3D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.animation.interpolation.ElasticBounceInterpolator;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class WelcomeWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/welcome_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/welcome";
    public static final String TITLE = "Welcome";

    @FXML
    private VBox root;
    @FXML
    private StackPane stackPane;
    @FXML
    private VBox welcomePage;
    @FXML
    private Label welcomeTo;
    @FXML
    private Label unitsEditorIDE;
    @FXML
    private ImageView welcomeIcon;
    @FXML
    private Label welcomeMessage;
    @FXML
    private Button letsGoButton;
    @FXML
    private VBox paginationPage;
    @FXML
    private StackPane pages;
    @FXML
    private VBox executablePage;
    @FXML
    private HBox executableContainer;
    @FXML
    private ComboBox<String> vendorSelection;
    @FXML
    private VBox languagePage;
    @FXML
    private TextField executablePath;
    @FXML
    private ComboBox<Language> language;
    @FXML
    private VBox toolsPage;
    @FXML
    private CheckBox useParticleEditor;
    @FXML
    private CheckBox useMapEditor;
    @FXML
    private VBox aiPage;
    @FXML
    private CheckBox enableAssistant;
    @FXML
    private VBox summaryPage;
    @FXML
    private VBox summary;
    @FXML
    private Pagination pagination;
    @FXML
    private Button previous;
    @FXML
    private Button next;

    // Pagination
    private Node currentPage;
    private Node nextPage;
    private Node[] pageNodes;

    private final SettingsManager settingsManager = SettingsManager.getInstance();

    @Override
    public void windowOpened() {
        super.windowOpened();
        // Set the pages array
        this.pageNodes = new Node[]{
                languagePage,
                executablePage,
                toolsPage,
                aiPage,
                summaryPage
        };
        // Setup resize handler and title bar
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 460, 460, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        new IslandsTitleBar.Builder(root, stage)
                .setTitle(TITLE)
                .enableMaximize(false)
                .install();
        // Initial view setup
        welcomePage.setVisible(true);
        paginationPage.setVisible(false);
        for (Node pageNode : pageNodes) {
            pageNode.setVisible(false);
        }
        pageNodes[0].setVisible(true);
        // Setup pagination
        currentPage = welcomePage;
        pagination.setPageCount(pageNodes.length);
        pagination.currentPageIndexProperty().addListener(this::onPageChanged);
        // Animate welcome message
        welcomeTo.setOpacity(0.0);
        unitsEditorIDE.setOpacity(0.0);
        welcomeIcon.setOpacity(0.0);
        welcomeMessage.setOpacity(0.0);
        letsGoButton.setOpacity(0.0);
        // -- Fades --
        FadeTransition fade1 = new FadeTransition(Duration.millis(1000), welcomeTo);
        fade1.setFromValue(0.0);
        fade1.setToValue(1.0);
        FadeTransition fade2 = new FadeTransition(Duration.millis(1000), unitsEditorIDE);
        fade2.setFromValue(0.0);
        fade2.setToValue(1.0);
        fade2.setDelay(Duration.millis(1000));
        FadeTransition fade3 = new FadeTransition(Duration.millis(500), welcomeIcon);
        fade3.setFromValue(0.0);
        fade3.setToValue(1.0);
        fade3.setDelay(Duration.millis(2000));
        fade1.playFromStart();
        fade2.playFromStart();
        fade3.playFromStart();
        // -- Animate Icon --
        RotateTransition rotateIcon = new RotateTransition(Duration.millis(1000), welcomeIcon);
        rotateIcon.setAxis(new Point3D(0, 0, 1));
        rotateIcon.setFromAngle(90);
        rotateIcon.setToAngle(0);
        rotateIcon.setDelay(Duration.millis(2000));
        rotateIcon.setInterpolator(new ElasticBounceInterpolator());
        rotateIcon.playFromStart();
        TranslateTransition translateIcon = new TranslateTransition(Duration.millis(1000), welcomeIcon);
        translateIcon.setFromX(0);
        translateIcon.setFromY(0);
        translateIcon.setToX(-145);
        translateIcon.setToY(-100);
        translateIcon.setDelay(Duration.millis(2500));
        translateIcon.setInterpolator(new ElasticBounceInterpolator(2, -20));
        ScaleTransition scaleIcon = new ScaleTransition(Duration.millis(1000), welcomeIcon);
        scaleIcon.setFromX(1.0);
        scaleIcon.setFromY(1.0);
        scaleIcon.setToX(0.5);
        scaleIcon.setToY(0.5);
        scaleIcon.setDelay(Duration.millis(2500));
        scaleIcon.setInterpolator(new ElasticBounceInterpolator(2, -20));
        translateIcon.playFromStart();
        scaleIcon.playFromStart();
        // -- Fade welcome message --
        FadeTransition fadeMessage = new FadeTransition(Duration.millis(1000), welcomeMessage);
        fadeMessage.setFromValue(0.0);
        fadeMessage.setToValue(1.0);
        fadeMessage.setDelay(Duration.millis(3500));
        fadeMessage.playFromStart();
        FadeTransition fadeButton = new FadeTransition(Duration.millis(1000), letsGoButton);
        fadeButton.setFromValue(0.0);
        fadeButton.setToValue(1.0);
        fadeButton.setDelay(Duration.millis(4000));
        fadeButton.playFromStart();
    }

    private void setupPage(int index) {
        ProgramSettings programSettings = settingsManager.getGlobal();
        switch (index) {
            case 0 -> {
                language.getItems().clear();
                language.getItems().addAll(Language.values());
                Language lang = programSettings.getEnum(ProgramSettings.KEY_LANGUAGE, Language.class);
                language.setValue(lang);
                language.valueProperty().removeListener(this::selectLanguage);
                language.valueProperty().addListener(this::selectLanguage);
            }
            case 1 -> {
                String exePath = programSettings.getString(ProgramSettings.KEY_EXECUTABLE_PATH);
                if (exePath != null)
                    executablePath.setText(exePath);
                int vendor = programSettings.getInt(ProgramSettings.KEY_GAME_VENDOR);
                executableContainer.setVisible(vendor == 1); // Standalone requires executable
                vendorSelection.valueProperty().removeListener(this::selectVendor);
                vendorSelection.valueProperty().addListener(this::selectVendor);
            }
            case 2 -> {
                Map<String, Boolean> map = programSettings.getMap(ProgramSettings.KEY_EXTERNAL_TOOLS, String.class,
                        Boolean.class);
                boolean particleEditor = map.get(ProgramSettings.KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR);
                boolean mapEditor = map.get(ProgramSettings.KEY_EXTERNAL_TOOLS_MAP_EDITOR);
                useParticleEditor.setSelected(particleEditor);
                useMapEditor.setSelected(mapEditor);
                useParticleEditor.selectedProperty().removeListener(this::onParticleEditorChanged);
                useParticleEditor.selectedProperty().addListener(this::onParticleEditorChanged);
                useMapEditor.selectedProperty().removeListener(this::onMapEditorChanged);
                useMapEditor.selectedProperty().addListener(this::onMapEditorChanged);
            }
            case 3 -> {
                boolean enableAI = programSettings.getBool(ProgramSettings.KEY_ENABLE_AI);
                enableAssistant.setSelected(enableAI);
                enableAssistant.selectedProperty().removeListener(this::onAiEnabledChanged);
                enableAssistant.selectedProperty().addListener(this::onAiEnabledChanged);
            }
            case 4 -> {
                String lang = programSettings.getEnum(ProgramSettings.KEY_LANGUAGE, Language.class).toString();
                String path = programSettings.getString(ProgramSettings.KEY_EXECUTABLE_PATH);
                List<String> tools = new ArrayList<>();
                Map<String, Boolean> map = programSettings.getMap(ProgramSettings.KEY_EXTERNAL_TOOLS, String.class,
                        Boolean.class);
                if (map.get(ProgramSettings.KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR)) {
                    tools.add("Particle Editor");
                }
                if (map.get(ProgramSettings.KEY_EXTERNAL_TOOLS_MAP_EDITOR)) {
                    tools.add("Map Editor");
                }
                boolean aiEnabled = programSettings.getBool(ProgramSettings.KEY_ENABLE_AI);
                String aiStatus = aiEnabled ? bundle.getString("summary.enabled") :
                        bundle.getString("summary.disabled");
                summary.getChildren().clear();
                summary.getChildren().addAll(
                        createSummaryRow(bundle.getString("summary.language"), lang),
                        createSummaryRow(bundle.getString("summary.executable"), path),
                        createSummaryRow(bundle.getString("summary.tools"), String.join(", ", tools)),
                        createSummaryRow(bundle.getString("summary.assistant"), aiStatus)
                );
            }
        }
    }

    private boolean isPageValid(int index) {
        ProgramSettings programSettings = settingsManager.getGlobal();
        return switch (index) {
            case 0 -> true;
            case 1 -> {
                int vendor = programSettings.getInt(ProgramSettings.KEY_GAME_VENDOR);
                String exePath = programSettings.getString(ProgramSettings.KEY_EXECUTABLE_PATH);
                yield exePath != null || vendor == 0;
            }
            case 2 -> true;
            case 3 -> true;
            case 4 -> true;
            default -> false;
        };
    }

    private int validateAllPages() {
        for (int i = 0; i < pageNodes.length; i++) {
            if (!isPageValid(i)) {
                return i;
            }
        }
        return -1;
    }

    private boolean validateCurrentPage() {
        int index = pagination.getCurrentPageIndex();
        boolean valid = isPageValid(index);
        next.setDisable(!valid);
        if (index == pageNodes.length - 1 && valid) {
            next.setText(bundle.getString("pagination.finish"));
        } else {
            next.setText(bundle.getString("pagination.next"));
        }
        return valid;
    }

    private void switchPage(Node page, boolean reverse) {
        animateCurrentPage(reverse);
        nextPage = page;
        animateNextPage(reverse);
    }

    private void animateCurrentPage(boolean reverse) {
        TranslateTransition translate = new TranslateTransition(Duration.millis(500), currentPage);
        if (reverse) {
            translate.setFromX(0);
            translate.setToX(stage.getWidth());
        } else {
            translate.setFromX(0);
            translate.setToX(-stage.getWidth());
        }
        translate.playFromStart();
        FadeTransition fade = new FadeTransition(Duration.millis(500), currentPage);
        fade.setFromValue(1.0);
        fade.setToValue(0.0);
        fade.playFromStart();
    }

    private void animateNextPage(boolean reverse) {
        boolean wasPreviousDisabled = previous.isDisabled();
        previous.setDisable(true);
        boolean wasNextDisabled = next.isDisabled();
        next.setDisable(true);
        pagination.setDisable(true);
        nextPage.setVisible(true);
        nextPage.setOpacity(0.0);
        TranslateTransition translate = new TranslateTransition(Duration.millis(500), nextPage);
        if (reverse) {
            translate.setFromX(-stage.getWidth());
            translate.setToX(0);
        } else {
            translate.setFromX(stage.getWidth());
            translate.setToX(0);
        }
        translate.playFromStart();
        FadeTransition fade = new FadeTransition(Duration.millis(500), nextPage);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.playFromStart();
        fade.setOnFinished(event -> {
            if (this.nextPage != null) {
                this.currentPage = nextPage;
                this.nextPage = null;
            }
            previous.setDisable(wasPreviousDisabled);
            next.setDisable(wasNextDisabled);
            pagination.setDisable(false);
        });
    }

    private HBox createSummaryRow(String label, String value) {
        HBox row = new HBox();
        row.setSpacing(16);
        Label labelNode = new Label(label);
        labelNode.setMinWidth(150);
        labelNode.getStyleClass().add("bold");
        Label valueNode = new Label(value);
        valueNode.setWrapText(true);
        row.getChildren().addAll(labelNode, valueNode);
        return row;
    }

    // -------------
    // FX Actions --
    // -------------

    private void onPageChanged(Observable observable, Number oldValue, Number newValue) {
        previous.setDisable(newValue.intValue() == 0);
        next.setDisable(!isPageValid(newValue.intValue()));
        setupPage(newValue.intValue());
        if (newValue.intValue() == pageNodes.length - 1 && isPageValid(newValue.intValue())) {
            next.setText(bundle.getString("pagination.finish"));
        } else {
            next.setText(bundle.getString("pagination.next"));
        }
        switchPage(pageNodes[newValue.intValue()], oldValue.intValue() > newValue.intValue());
    }

    @FXML
    private void letsGoClicked(ActionEvent actionEvent) {
        currentPage = welcomePage;
        switchPage(paginationPage, false);
        onPageChanged(null, -1, 0);
    }

    @FXML
    private void previousPage(ActionEvent actionEvent) {
        int index = pagination.getCurrentPageIndex();
        pagination.setCurrentPageIndex((index - 1) % pageNodes.length);
    }

    @FXML
    private void nextPage(ActionEvent actionEvent) {
        int index = pagination.getCurrentPageIndex();
        int complete = validateAllPages();
        if (index == pageNodes.length - 1 && complete == -1) {
            // Save Settings
            settingsManager.getGlobal().set(ProgramSettings.KEY_STARTUP_COMPLETE, true);
            settingsManager.getGlobal().save();
            // Close Window
            hideWindow();
            // Open Recent Projects Window
            new WindowBuilder()
                    .setLayoutFile(RecentProjectsWindow.LAYOUT)
                    .setTitle(RecentProjectsWindow.TITLE)
                    .setResourceBundle(RecentProjectsWindow.BUNDLE)
                    .setCustomTitleBar(true)
                    .setMinHeight(460).setMinWidth(600)
                    .create();
        } else if (index == pageNodes.length - 1 && complete >= 0) {
            pagination.setCurrentPageIndex(complete % pageNodes.length);
        } else {
            pagination.setCurrentPageIndex((index + 1) % pageNodes.length);
        }
    }

    @FXML
    private void selectExecutable(ActionEvent actionEvent) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(bundle.getString("file_chooser.executable.title"));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(bundle.getString("file_chooser.executable.filter"), "*.exe", "*.bat",
                        "*.sh")
        );

        File selectedFile = chooser.showOpenDialog(stage);
        if (selectedFile != null) {
            executablePath.setText(selectedFile.getAbsolutePath());
            settingsManager.getGlobal().set(ProgramSettings.KEY_EXECUTABLE_PATH, selectedFile.getAbsolutePath());
            if (validateCurrentPage()) {
                settingsManager.getGlobal().save();
            }
        }
    }

    private void selectLanguage(Observable observable, Language oldValue, Language newValue) {
        if (newValue == null) return;
        settingsManager.getGlobal().set(ProgramSettings.KEY_LANGUAGE, newValue);
        settingsManager.getGlobal().save();
    }

    private void onParticleEditorChanged(Observable observable, Boolean oldValue, Boolean newValue) {
        if (newValue == null) return;
        Map<String, Boolean> map = settingsManager.getGlobal()
                .getMap(ProgramSettings.KEY_EXTERNAL_TOOLS, String.class, Boolean.class);
        map.put(ProgramSettings.KEY_EXTERNAL_TOOLS_PARTICLE_EDITOR, newValue);
        settingsManager.getGlobal().set(ProgramSettings.KEY_EXTERNAL_TOOLS, map);
        settingsManager.getGlobal().save();
    }

    private void onMapEditorChanged(Observable observable, Boolean oldValue, Boolean newValue) {
        Map<String, Boolean> map = settingsManager.getGlobal()
                .getMap(ProgramSettings.KEY_EXTERNAL_TOOLS, String.class, Boolean.class);
        map.put(ProgramSettings.KEY_EXTERNAL_TOOLS_MAP_EDITOR, newValue);
        settingsManager.getGlobal().set(ProgramSettings.KEY_EXTERNAL_TOOLS, map);
        settingsManager.getGlobal().save();
    }

    private void onAiEnabledChanged(Observable observable, Boolean oldValue, Boolean newValue) {
        settingsManager.getGlobal().set(ProgramSettings.KEY_ENABLE_AI, newValue);
        settingsManager.getGlobal().save();
    }

    private void selectVendor(Observable observable, String oldValue, String newValue) {
        if (newValue == null) return;
        int index = vendorSelection.getSelectionModel().getSelectedIndex();
        settingsManager.getGlobal().set(ProgramSettings.KEY_GAME_VENDOR, index);
        settingsManager.getGlobal().save();
        executableContainer.setVisible(index == 1);
        validateCurrentPage();
    }
}
