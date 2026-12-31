package org.rawedit.unitseditor.components.dialog;

import org.rawedit.unitseditor.settings.Language;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Pair;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.javafx.ResizeHandler;
import org.rawedit.javafx.window.WindowBuilder;
import org.rawedit.unitseditor.components.AssetBrowser;
import org.rawedit.unitseditor.components.IslandsTitleBar;

import java.io.File;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Function;
import java.util.function.Predicate;

public class AssetChooser {

    private Stage dialog;
    private AssetBrowser assetBrowser;
    private TextField assetNameField;

    private final File assetDirectory;
    private final String fileExtension;

    private File selectedAsset;

    private final ResourceBundle bundle;

    public AssetChooser(File assetDirectory, String fileExtension,
                        Function<File, Image> previewGenerator) {
        this(assetDirectory, fileExtension, previewGenerator, null);
    }

    public AssetChooser(File assetDirectory, String fileExtension,
                        Function<File, Image> previewGenerator,
                        Predicate<File> validator) {
        this.assetDirectory = assetDirectory;
        this.fileExtension = fileExtension;
        // load resource bundle for UI strings
        this.bundle = ResourceBundle.getBundle("org.rawedit.unitseditor.bundle.components", Language.getLocale());

        initializeDialog(previewGenerator, validator);
    }

    private void initializeDialog(Function<File, Image> previewGenerator,
                                  Predicate<File> validator) {
        VBox root = new VBox();
        root.getStyleClass().add("islands-window");
        BorderPane pane = new BorderPane();

        // Asset Browser
        assetBrowser = new AssetBrowser(assetDirectory, fileExtension, previewGenerator, validator);
        assetBrowser.setOnAssetSelected(() -> {
            File selected = assetBrowser.getSelectedAsset();
            if (selected != null) {
                assetNameField.setText(selected.getName());
            }
        });

        assetBrowser.setOnAssetDoubleClicked(this::selectAsset);

        pane.setCenter(assetBrowser);

        // Bottom panel
        HBox bottomPanel = new HBox(10);
        bottomPanel.setPadding(new Insets(10));
        bottomPanel.setAlignment(Pos.CENTER_LEFT);

        Label assetNameLabel = new Label(bundle.getString("label.asset_name"));
        assetNameField = new TextField();
        assetNameField.setPromptText(bundle.getString("prompt.asset_name"));
        HBox.setHgrow(assetNameField, Priority.ALWAYS);

        Button selectButton = new Button(bundle.getString("button.select"));
        selectButton.setDefaultButton(true);
        selectButton.setOnAction(e -> selectAsset());

        Button cancelButton = new Button(bundle.getString("button.cancel"));
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> {
            selectedAsset = null;
            dialog.close();
        });

        bottomPanel.getChildren().addAll(assetNameLabel, assetNameField, selectButton, cancelButton);

        pane.setBottom(bottomPanel);
        VBox.setVgrow(pane, Priority.ALWAYS);
        root.getChildren().add(pane);

        Pair<Scene, Stage> pair = WindowBuilder.empty(root, 800, 600);
        dialog = pair.getValue();
        dialog.setTitle(bundle.getString("dialog.choose_asset"));
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.initModality(Modality.APPLICATION_MODAL);
        Scene scene = pair.getKey();
        scene.setFill(Color.TRANSPARENT);
        // Window Components
        IslandsTitleBar titleBar = new IslandsTitleBar.Builder(root, dialog)
                .setTitle(bundle.getString("dialog.choose_asset"))
                .enableMaximize(false)
                .enableMinimize(false)
                .install();
        titleBar.updateCloseButtonCorner(8);
        ResizeHandler resizeHandler = new ResizeHandler(dialog, (Region) scene.getRoot(), 800, 600, Double.MAX_VALUE,
                Double.MAX_VALUE);
        resizeHandler.setEnableDrag(false);
        resizeHandler.install();
    }

    private void selectAsset() {
        String assetName = assetNameField.getText().trim();

        if (assetName.isEmpty()) {
            new DialogBuilder()
                    .setAlertType(Alert.AlertType.WARNING)
                    .setTitle(bundle.getString("alert.no_asset_selected.title"))
                    .setContentText(bundle.getString("alert.no_asset_selected.content"))
                    .build()
                    .showAndWait();
            return;
        }

        File assetFile = findAssetFile(assetName);

        if (assetFile == null || !assetFile.exists()) {
            Alert alert = new DialogBuilder()
                    .setAlertType(Alert.AlertType.WARNING)
                    .setTitle(bundle.getString("alert.asset_not_found.title"))
                    .setHeaderText(bundle.getString("alert.asset_not_found.header"))
                    .setContentText(String.format(bundle.getString("alert.asset_not_found.content"), assetName))
                    .build();

            ButtonType useAnyway = new ButtonType(bundle.getString("alert.button.use_anyway"));
            ButtonType cancel = new ButtonType(bundle.getString("alert.button.cancel"),
                    ButtonBar.ButtonData.CANCEL_CLOSE);

            alert.getButtonTypes().setAll(useAnyway, cancel);

            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == useAnyway) {
                selectedAsset = new File(assetDirectory, assetName);
                dialog.close();
            }

            return;
        }

        selectedAsset = assetFile;
        dialog.close();
    }

    private File findAssetFile(String assetName) {
        // Direct match
        File direct = new File(assetDirectory, assetName);
        if (direct.exists()) {
            return direct;
        }

        // Add extension if missing
        if (!assetName.toLowerCase().endsWith(fileExtension.toLowerCase())) {
            String ext = fileExtension.startsWith(".") ? fileExtension : "." + fileExtension;
            File withExt = new File(assetDirectory, assetName + ext);
            if (withExt.exists()) {
                return withExt;
            }
        }

        // Search in subdirectories
        return searchInDirectory(assetDirectory, assetName);
    }

    private File searchInDirectory(File directory, String assetName) {
        File[] files = directory.listFiles();
        if (files == null) return null;

        for (File file : files) {
            if (file.isDirectory()) {
                File found = searchInDirectory(file, assetName);
                if (found != null) return found;
            } else if (file.getName().equalsIgnoreCase(assetName)) {
                return file;
            }
        }

        return null;
    }

    public Optional<File> showAndWait() {
        dialog.showAndWait();
        return Optional.ofNullable(selectedAsset);
    }

    public void setInitialAsset(String assetName) {
        if (assetName != null && !assetName.isEmpty()) {
            assetNameField.setText(assetName);
        }
    }
}

