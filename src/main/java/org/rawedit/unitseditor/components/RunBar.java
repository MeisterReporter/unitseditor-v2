package org.rawedit.unitseditor.components;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.launcher.GameRunner;
import org.rawedit.unitseditor.launcher.RunConfiguration;
import org.rawedit.unitseditor.launcher.RunConfigurations;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.window.RunConfigurationsWindow;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * Chooses a run configuration, starts it and stops it again.
 */
public class RunBar extends HBox implements GameRunner.Listener {

    private static final Logger log = Logger.getClientInstance();
    private static final String ICONS = "/org/rawedit/unitseditor/assets/icons/";

    private final ResourceBundle texts = ResourceBundle.getBundle(RunConfigurationsWindow.BUNDLE,
            Language.getLocale(), RunBar.class.getClassLoader());
    private final Project project;
    private final Runnable saveFiles;
    private final RunConfigurations configurations;
    private final GameRunner runner;

    private final MenuButton choice = new MenuButton();
    private final Button play = new Button();
    private final Button stop = new Button();
    private volatile String lastFailure;

    /**
     * @param saveFiles saves every changed file, for configurations that want it
     */
    public RunBar(Project project, Runnable saveFiles) {
        this.project = project;
        this.saveFiles = saveFiles;
        configurations = RunConfigurations.of(project);
        runner = new GameRunner(project, this::confirmSteamRestart, this);

        setAlignment(Pos.CENTER_LEFT);
        setSpacing(4);
        setMaxHeight(USE_PREF_SIZE);
        choice.getStyleClass().add("run-choice");
        choice.setMnemonicParsing(false);
        choice.setFocusTraversable(false);
        play.setFocusTraversable(false);
        stop.setFocusTraversable(false);
        play.getStyleClass().add("icon-button");
        play.setStyle("-fx-padding: 2px");
        play.setOnAction(e -> start(configurations.selected()));
        stop.getStyleClass().add("icon-button");
        stop.setStyle("-fx-padding: 2px");
        stop.setGraphic(icon("stop.svg", "#ea6d6d"));
        stop.setTooltip(new Tooltip(texts.getString("stop")));
        stop.setOnAction(e -> runner.stop());
        getChildren().addAll(choice, play, stop);
        showChoice();
        show(GameRunner.State.IDLE);
    }

    public RunConfigurations configurations() {
        return configurations;
    }

    public GameRunner runner() {
        return runner;
    }

    /** Starts a configuration and tells the user if that fails. */
    public void start(RunConfiguration run) {
        try {
            launch(run);
        } catch (IOException e) {
            failed(e.getMessage());
        }
    }

    private void launch(RunConfiguration run) throws IOException {
        lastFailure = null;
        if (run.saveFirst()) saveFiles.run();
        runner.start(run);
    }

    /**
     * Starts a configuration for an agent, from any other thread than the interface's.
     *
     * @return what happened
     * @throws IOException if the game cannot be started
     */
    public String startForAgent(String name) throws IOException, InterruptedException {
        RunConfiguration run = configurations.find(name);
        if (run == null) throw new IOException("There is no run configuration '" + name + "'.");
        CompletableFuture<Void> started = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                launch(run);
                started.complete(null);
            } catch (IOException e) {
                started.completeExceptionally(e);
            }
        });
        try {
            started.get();
        } catch (ExecutionException e) {
            throw new IOException(e.getCause().getMessage());
        }
        // Wrong arguments or broken data end the game at once
        for (int i = 0; i < 30 && runner.state() != GameRunner.State.IDLE; i++) Thread.sleep(100);
        if (lastFailure != null) throw new IOException(lastFailure);
        return runner.state() == GameRunner.State.IDLE
                ? "'%s' was started and has already ended.".formatted(name) : "'%s' is starting.".formatted(name);
    }

    public void openConfigurations() {
        RunConfigurationsWindow window = (RunConfigurationsWindow) new WindowBuilder()
                .setLayoutFile(RunConfigurationsWindow.LAYOUT)
                .setTitle(RunConfigurationsWindow.TITLE)
                .setResourceBundle(RunConfigurationsWindow.BUNDLE)
                .setCustomTitleBar(true)
                .setMinHeight(460).setMinWidth(680)
                .setArgs(configurations)
                .create();
        window.setOnSaved(this::showChoice);
    }

    private void showChoice() {
        RunConfiguration selected = configurations.selected();
        choice.setText(selected.name());
        play.setTooltip(new Tooltip(texts.getString("play").formatted(selected.name())));
        choice.getItems().clear();
        ToggleGroup group = new ToggleGroup();
        for (RunConfiguration run : configurations.all()) {
            RadioMenuItem item = new RadioMenuItem(run.name());
            item.setMnemonicParsing(false);
            item.setToggleGroup(group);
            item.setSelected(run.equals(selected));
            item.setOnAction(e -> {
                configurations.select(run.name());
                showChoice();
            });
            choice.getItems().add(item);
        }
        MenuItem edit = new MenuItem(texts.getString("edit"));
        edit.setOnAction(e -> openConfigurations());
        choice.getItems().addAll(new SeparatorMenuItem(), edit);
    }

    // ---------
    // Runner --
    // ---------

    @Override
    public void changed(GameRunner.State state) {
        Platform.runLater(() -> show(state));
    }

    private void show(GameRunner.State state) {
        boolean idle = state == GameRunner.State.IDLE;
        if (state == GameRunner.State.STARTING) {
            ProgressIndicator progress = new ProgressIndicator();
            progress.getStyleClass().add("white");
            progress.setPrefSize(24, 24);
            play.setGraphic(progress);
        } else {
            play.setGraphic(icon("play_arrow.svg", idle ? "#57965c" : "#5a5d63"));
        }
        play.setMouseTransparent(!idle);
        choice.setMouseTransparent(!idle);
        choice.setOpacity(idle ? 1 : 0.7);
        stop.setVisible(!idle);
        stop.setManaged(!idle);
    }

    @Override
    public void failed(String message) {
        lastFailure = message == null ? texts.getString("failed") : message;
        Platform.runLater(() -> NotificationManager.getInstance().show(
                new Notification(texts.getString("failed"), lastFailure)
                        .addAction(texts.getString("edit"), this::openConfigurations).persistent()));
    }

    @Override
    public void checked(String report) {
        File file = new File(project.path(), ".ue/eaw-advanced-check.txt");
        try {
            Files.writeString(file.toPath(), report);
            Platform.runLater(() -> Instance.forceOpenEditor(file, "txt"));
        } catch (IOException e) {
            log.error(e);
            failed(e.getMessage());
        }
    }

    /** Asks on the interface's thread and waits for the answer on the runner's. */
    private boolean confirmSteamRestart() {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        Platform.runLater(() -> {
            ButtonType restart = new ButtonType(texts.getString("steam.restart"), ButtonBar.ButtonData.OK_DONE);
            Alert alert = new DialogBuilder().setAlertType(Alert.AlertType.WARNING)
                    .setTitle(texts.getString("steam.title"))
                    .setHeaderText(texts.getString("steam.header"))
                    .setContentText(texts.getString("steam.content"))
                    .build();
            alert.getButtonTypes().setAll(restart, new ButtonType(texts.getString("cancel"), ButtonBar.ButtonData.CANCEL_CLOSE));
            answer.complete(alert.showAndWait().orElse(null) == restart);
        });
        return answer.join();
    }

    private static SvgImageView icon(String name, String color) {
        SvgImageView icon = new SvgImageView();
        icon.setFitWidth(24);
        icon.setFitHeight(24);
        icon.setPath(ICONS + name);
        icon.setEffect(new javafx.scene.effect.Blend(javafx.scene.effect.BlendMode.SRC_ATOP, null,
                new javafx.scene.effect.ColorInput(0, 0, 24, 24, javafx.scene.paint.Color.web(color))));
        return icon;
    }
}
