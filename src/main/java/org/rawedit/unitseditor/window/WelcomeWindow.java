package org.rawedit.unitseditor.window;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import org.rawedit.ai.llm.ModelProvider;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.settings.ProgramSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.util.ResourceBundle;

import static org.rawedit.unitseditor.components.Form.hint;
import static org.rawedit.unitseditor.components.Form.page;
import static org.rawedit.unitseditor.components.Form.row;

/**
 * The first start: asks only for what cannot be found out.
 */
public class WelcomeWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/welcome_window.fxml";
    public static final String BUNDLE = "org/rawedit/unitseditor/bundle/welcome";
    public static final String TITLE = "Units Editor";

    @FXML
    private VBox root;
    @FXML
    private ScrollPane content;
    @FXML
    private Button start;

    private final ProgramSettings settings = SettingsManager.getInstance().getGlobal();

    @Override
    public void windowOpened() {
        super.windowOpened();
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 560, 480, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        new IslandsTitleBar.Builder(root, stage).setTitle(TITLE).enableMaximize(false).install();

        ComboBox<Language> language = new ComboBox<>();
        language.getItems().addAll(Language.values());
        language.setValue(settings.getEnum(ProgramSettings.KEY_LANGUAGE, Language.class));
        language.valueProperty().addListener((obs, old, value) -> {
            settings.set(ProgramSettings.KEY_LANGUAGE, value);
            settings.save();
            reopen();
        });

        Label state = hint("");
        showGame(state, GameLocator.findInstallation(), "game.missing");
        Button browse = new Button(text("browse"));
        browse.setOnAction(e -> {
            File folder = new DirectoryChooser().showDialog(stage);
            if (folder == null) return;
            GameLocator.Installation game = GameLocator.installationAt(folder);
            if (game != null) settings.set(ProgramSettings.KEY_EXECUTABLE_PATH, folder.getPath());
            showGame(state, game, "game.wrong");
        });

        CheckBox copilot = new CheckBox(text("copilot.enable"));
        copilot.setSelected(settings.getBool(ProgramSettings.KEY_ENABLE_AI));
        copilot.selectedProperty().addListener((obs, old, on) -> {
            settings.set(ProgramSettings.KEY_ENABLE_AI, on);
            // Nothing leaves the computer unless somebody chooses a provider
            if (on) settings.set(ProgramSettings.KEY_AI_PROVIDER, ModelProvider.OLLAMA.toString());
        });

        content.setContent(page(row(text("language"), language), row(text("game"), browse, state),
                row(text("copilot"), copilot, hint(text("copilot.hint")))));
        start.requestFocus();
    }

    private void showGame(Label state, GameLocator.Installation game, String missing) {
        state.setText(game == null ? text(missing) : text("game.detected").formatted(game.root()));
    }

    /** Shows the window again in the chosen language. */
    private void reopen() {
        ResourceBundle.clearCache(getClass().getClassLoader());
        new org.rawedit.javafx.window.WindowBuilder()
                .setLayoutFile(LAYOUT).setTitle(TITLE).setResourceBundle(BUNDLE)
                .setCustomTitleBar(true).setMinHeight(600).setMinWidth(640)
                .create();
        hideWindow();
    }

    private String text(String key) {
        return bundle.getString(key);
    }

    @FXML
    private void onStart() {
        settings.set(ProgramSettings.KEY_STARTUP_COMPLETE, true);
        settings.save();
        ProjectWindows.showChooser();
        hideWindow();
    }
}
