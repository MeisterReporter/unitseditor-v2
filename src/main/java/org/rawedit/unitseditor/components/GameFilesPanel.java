package org.rawedit.unitseditor.components;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editor.GameFiles;
import org.rawedit.unitseditor.IconManager;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.TreeSet;

/**
 * Finds files among everything the game loads, also inside of archives. Each path is listed once, with the version that
 * wins.
 */
public final class GameFilesPanel extends VBox {

    private static final int RESULTS = 2000;

    private final ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
            Language.getLocale(), GameFilesPanel.class.getClassLoader());
    private final TextField query = new TextField();
    private final ComboBox<String> type = new ComboBox<>();
    private final ListView<ResourceLocation> results = new ListView<>();
    private final Label count = new Label();
    private int searches;

    public GameFilesPanel() {
        getStyleClass().add("docs-panel");
        setMinWidth(250);
        setPrefWidth(320);
        Label title = new Label(texts.getString("game_files.title"));
        title.getStyleClass().add("settings-label");
        Label hint = new Label(texts.getString("game_files.hint"));
        hint.getStyleClass().add("settings-hint");
        hint.setWrapText(true);
        hint.setMinHeight(USE_PREF_SIZE);
        query.setPromptText(texts.getString("game_files.search"));
        HBox.setHgrow(query, Priority.ALWAYS);
        String all = texts.getString("game_files.all_types");
        type.getItems().add(all);
        type.setValue(all);
        type.setMinWidth(120);
        count.getStyleClass().add("settings-hint");
        results.setCellFactory(list -> new Cell());
        VBox.setVgrow(results, Priority.ALWAYS);
        getChildren().addAll(title, hint, new HBox(8, query, type), results, count);

        PauseTransition delay = new PauseTransition(Duration.millis(150));
        delay.setOnFinished(e -> search());
        query.textProperty().addListener((obs, old, value) -> delay.playFromStart());
        type.valueProperty().addListener((obs, old, value) -> search());
        type.setOnShowing(e -> updateTypes(all));
        query.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) results.requestFocus();
        });
        results.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) open(results.getSelectionModel().getSelectedItem());
        });
        MenuItem openItem = new MenuItem(texts.getString("game_files.open"));
        openItem.setOnAction(e -> open(results.getSelectionModel().getSelectedItem()));
        MenuItem copyItem = new MenuItem(texts.getString("game_file.copy"));
        copyItem.setOnAction(e -> {
            ResourceLocation location = results.getSelectionModel().getSelectedItem();
            File copy = location == null ? null : GameFiles.copyToMod(location);
            if (copy != null) Instance.openEditor(copy, -1, -1);
        });
        ContextMenu menu = new ContextMenu(openItem, copyItem);
        menu.setOnShowing(e -> {
            ResourceLocation location = results.getSelectionModel().getSelectedItem();
            copyItem.setDisable(location == null || location.isLoose() && location.tier().editable());
        });
        results.setContextMenu(menu);
        search();
    }

    private void updateTypes(String all) {
        ResourceIndex resources = Instance.getResources();
        if (resources == null || type.getItems().size() > 1) return;
        TreeSet<String> found = new TreeSet<>();
        for (ResourceLocation location : resources.all()) found.add(typeOf(location));
        found.remove("");
        type.getItems().add(all);
        type.getItems().remove(0);
        type.getItems().addAll(found);
    }

    private static String typeOf(ResourceLocation location) {
        return FilenameUtils.getExtension(location.path()).toLowerCase(Locale.ROOT);
    }

    /** Shows the panel ready to type. */
    public void focusQuery() {
        search();
        Platform.runLater(query::requestFocus);
    }

    /** Searches again, also after files changed. */
    public void search() {
        ResourceIndex resources = Instance.getResources();
        if (resources == null) {
            count.setText(texts.getString("game_files.loading"));
            PauseTransition again = new PauseTransition(Duration.seconds(1));
            again.setOnFinished(e -> {
                if (getScene() != null) search();
            });
            again.play();
            return;
        }
        int own = ++searches;
        String wanted = query.getText().trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        String extension = type.getItems().indexOf(type.getValue()) <= 0 ? null : type.getValue();
        Thread thread = new Thread(() -> {
            List<ResourceLocation> found = resources.all().stream()
                    .filter(l -> (extension == null || typeOf(l).equals(extension))
                            && (wanted.isEmpty() || l.path().toLowerCase(Locale.ROOT).contains(wanted)))
                    .sorted(Comparator.comparing((ResourceLocation l) -> l.fileName().toLowerCase(Locale.ROOT)))
                    .toList();
            Platform.runLater(() -> {
                if (own != searches) return;
                results.getItems().setAll(found.subList(0, Math.min(RESULTS, found.size())));
                count.setText(found.size() > RESULTS
                        ? texts.getString("game_files.count_shown").formatted(found.size(), RESULTS)
                        : texts.getString("game_files.count").formatted(found.size()));
            });
        }, "Search game files");
        thread.setDaemon(true);
        thread.start();
    }

    private static void open(ResourceLocation location) {
        if (location != null) Instance.openEditor(ResourceCache.fileOf(location), -1, -1);
    }

    private static final class Cell extends ListCell<ResourceLocation> {

        Cell() {
            setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !isEmpty()) open(getItem());
            });
        }

        @Override
        protected void updateItem(ResourceLocation location, boolean empty) {
            super.updateItem(location, empty);
            if (empty || location == null) {
                setGraphic(null);
                return;
            }
            String folder = location.path().substring(0, Math.max(0, location.path().lastIndexOf('/')));
            Label name = new Label(location.fileName());
            Label source = new Label(location.describe() + "  ·  " + folder);
            source.getStyleClass().add("settings-hint");
            VBox text = new VBox(name, source);
            text.setMinWidth(0);
            HBox row = new HBox(8, IconManager.createIconView(IconManager.getIconForFile(location.fileName())), text);
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            // Long paths are cut off instead of making the list scroll sideways
            row.maxWidthProperty().bind(getListView().widthProperty().subtract(36));
            setGraphic(row);
        }
    }
}
