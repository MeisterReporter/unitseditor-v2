package org.rawedit.unitseditor.window;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.BaseWindow;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.components.IslandsTitleBar;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.vfs.GameLocator;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Shows when no mod is open: the mods opened before, those that are installed, and ways to open or create another.
 */
public class RecentProjectsWindow extends BaseWindow {

    public static final String LAYOUT = "org/rawedit/unitseditor/window/recent_projects_window.fxml";
    public static final String BUNDLE = "org.rawedit.unitseditor.bundle.recent_projects";

    /** A mod, or a heading if there is no path. */
    private record Entry(String name, String path, boolean recent) {
    }

    @FXML
    private VBox root;
    @FXML
    private ListView<Entry> mods;

    private List<GameLocator.InstalledMod> installed = List.of();

    @Override
    public void windowOpened() {
        super.windowOpened();
        ResizeHandler resizeHandler = new ResizeHandler(stage, (Region) scene.getRoot(), 560, 400, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
        new IslandsTitleBar.Builder(root, stage).setTitle(MainWindow.TITLE).enableMaximize(false).install();

        Label empty = new Label(text("empty"));
        empty.setWrapText(true);
        empty.getStyleClass().add("settings-hint");
        mods.setPlaceholder(empty);
        mods.setCellFactory(list -> new ModCell());
        mods.setOnKeyPressed(e -> {
            Entry selected = mods.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.ENTER && selected != null && selected.path() != null) open(selected.path());
        });
        show();

        Thread search = new Thread(() -> {
            List<GameLocator.InstalledMod> found = GameLocator.findMods();
            Platform.runLater(() -> {
                installed = found;
                show();
            });
        }, "Find mods");
        search.setDaemon(true);
        search.start();
    }

    private void show() {
        List<Entry> entries = new ArrayList<>();
        List<String> recent = ProjectWindows.recent();
        if (!recent.isEmpty()) entries.add(new Entry(text("recent"), null, false));
        recent.forEach(path -> entries.add(new Entry(nameOf(path), path, true)));
        List<GameLocator.InstalledMod> others = installed.stream()
                .filter(mod -> !recent.contains(mod.folder().getAbsolutePath())).toList();
        if (!others.isEmpty()) entries.add(new Entry(text("installed"), null, false));
        others.forEach(mod -> entries.add(new Entry(mod.name(), mod.folder().getAbsolutePath(), false)));
        mods.getItems().setAll(entries);
    }

    /** Mods from the workshop lie in folders that only have a number. */
    private String nameOf(String path) {
        return installed.stream().filter(mod -> mod.folder().getAbsolutePath().equals(path))
                .map(GameLocator.InstalledMod::name).findFirst().orElse(new File(path).getName());
    }

    private void open(String path) {
        ProjectWindows.open(path);
        hideWindow();
    }

    private String text(String key) {
        return bundle.getString(key);
    }

    private void showError(String message) {
        new DialogBuilder().setAlertType(Alert.AlertType.ERROR).setTitle(text("new.title"))
                .setHeaderText(text("new.title")).setContentText(message).build().showAndWait();
    }

    // -------------
    // FX Actions --
    // -------------

    @FXML
    private void onOpen() {
        String folder = ProjectWindows.chooseFolder(stage);
        if (folder != null) open(folder);
    }

    @FXML
    private void onNew() {
        // The game finds mods on its own only in its Mods folder
        GameLocator.Installation game = GameLocator.findInstallation();
        File data = game == null ? null : game.focData() != null ? game.focData() : game.eawData();
        File place = data == null ? null : new File(data.getParentFile(), "Mods");
        if (place == null || !(place.isDirectory() || data.getParentFile().canWrite())) {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(text("new.choose"));
            place = chooser.showDialog(stage);
            if (place == null) return;
        }
        TextInputDialog dialog = new TextInputDialog();
        dialog.initOwner(stage);
        dialog.setTitle(text("new.title"));
        dialog.setHeaderText(text("new.header"));
        dialog.setContentText(text("new.place").formatted(place));
        dialog.getDialogPane().getStylesheets().setAll(scene.getStylesheets());
        Optional<String> name = dialog.showAndWait().map(n -> n.replaceAll("[\\\\/:*?\"<>|]", "").strip())
                .filter(n -> !n.isEmpty() && !n.startsWith("."));
        if (name.isEmpty()) return;
        File mod = new File(place, name.get());
        if (mod.exists()) {
            showError(text("new.exists").formatted(mod));
            return;
        }
        try {
            for (String folder : List.of("XML", "Scripts", "Text", "Art/Models", "Art/Textures", "Audio")) {
                Files.createDirectories(mod.toPath().resolve("Data").resolve(folder));
            }
        } catch (IOException e) {
            showError(text("new.failed").formatted(e.getMessage()));
            return;
        }
        open(mod.getAbsolutePath());
    }

    @FXML
    private void onSettings() {
        ProgramSettingsWindow.open(ProgramSettingsWindow.Page.GENERAL, () -> {
        });
    }

    private final class ModCell extends ListCell<Entry> {

        private ModCell() {
            setOnMouseClicked(e -> {
                if (!isEmpty() && getItem().path() != null && e.getClickCount() == 1) open(getItem().path());
            });
        }

        @Override
        protected void updateItem(Entry entry, boolean empty) {
            super.updateItem(entry, empty);
            setText(null);
            setGraphic(null);
            setDisable(!empty && entry != null && entry.path() == null);
            if (empty || entry == null) return;
            Label name = new Label(entry.name());
            if (entry.path() == null) {
                name.getStyleClass().add("settings-hint");
                setGraphic(name);
                return;
            }
            name.getStyleClass().add("settings-label");
            Label path = new Label(entry.path());
            path.getStyleClass().add("settings-hint");
            // The end of a path says more than its start
            path.setTextOverrun(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS);
            VBox texts = new VBox(2, name, path);
            texts.setMinWidth(0);
            HBox.setHgrow(texts, Priority.ALWAYS);
            HBox row = new HBox(8, texts);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setMinWidth(0);
            row.setPrefWidth(0);
            if (entry.recent()) {
                SvgImageView icon = new SvgImageView();
                icon.setPath("/org/rawedit/unitseditor/assets/icons/close.svg");
                icon.setFitWidth(14);
                icon.setFitHeight(14);
                Button forget = new Button(null, icon);
                forget.getStyleClass().add("icon-button");
                forget.setTooltip(new Tooltip(text("forget")));
                forget.setOnAction(e -> {
                    ProjectWindows.forget(entry.path());
                    show();
                });
                row.getChildren().add(forget);
            }
            setGraphic(row);
        }
    }
}
