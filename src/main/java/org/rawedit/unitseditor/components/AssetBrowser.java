package org.rawedit.unitseditor.components;

import org.rawedit.unitseditor.settings.Language;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;
import org.controlsfx.control.GridCell;
import org.controlsfx.control.GridView;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.IconManager;

import java.io.File;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Predicate;

public class AssetBrowser extends BorderPane {

    private static final Logger log = Logger.getClientInstance();

    private final File assetDirectory;
    private final String fileExtension;
    private final Predicate<File> validator;
    private final Function<File, Image> previewGenerator;

    private GridView<File> gridView;
    private TextField searchField;

    private final ObservableList<File> allAssets = FXCollections.observableArrayList();
    private final ObservableList<File> filteredAssets = FXCollections.observableArrayList();

    private ExecutorService imageLoadExecutor;
    private Task<ObservableList<File>> currentFilterTask;

    private File selectedAsset;
    private AssetGridCell selectedCell;

    private Runnable onAssetSelected;
    private Runnable onAssetDoubleClicked;

    private static final double CELL_WIDTH = 130;
    private static final double CELL_HEIGHT = 140;

    private Image placeholderImage;

    private final ResourceBundle bundle;

    public AssetBrowser(File assetDirectory, String fileExtension,
                        Function<File, Image> previewGenerator) {
        this(assetDirectory, fileExtension, previewGenerator, null);
    }

    public AssetBrowser(File assetDirectory, String fileExtension,
                        Function<File, Image> previewGenerator,
                        Predicate<File> validator) {
        this.assetDirectory = assetDirectory;
        this.fileExtension = fileExtension;
        this.previewGenerator = previewGenerator;
        this.validator = validator;
        // load resource bundle for UI strings
        this.bundle = ResourceBundle.getBundle("org.rawedit.unitseditor.bundle.components", Language.getLocale());

        imageLoadExecutor = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors(), r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });

        loadPlaceholder();
        initializeUI();
        loadAssets();
    }

    private void loadPlaceholder() {
        try {
            placeholderImage = IconManager.getIcon(IconManager.FILE, 50);
        } catch (Exception e) {
            placeholderImage = null;
        }
    }

    private void initializeUI() {
        HBox searchBar = new HBox(10);
        searchBar.setPadding(new Insets(10));
        searchBar.setAlignment(Pos.CENTER_LEFT);

        searchField = new TextField();
        searchField.setPromptText(bundle.getString("search.prompt"));
        final PauseTransition debounce = new PauseTransition(
                Duration.millis(300)
        );

        searchField.textProperty().addListener((obs, old, newVal) -> {
            debounce.setOnFinished(event -> filterAssets(newVal));
            debounce.playFromStart();
        });
        searchField.textProperty().addListener((obs, old, newVal) -> filterAssets(newVal));
        HBox.setHgrow(searchField, Priority.ALWAYS);

        Button refreshButton = new Button(bundle.getString("button.refresh"));
        refreshButton.setOnAction(e -> loadAssets());

        Label countLabel = new Label();
        filteredAssets.addListener((ListChangeListener.Change<? extends File> c) -> {
            countLabel.setText(String.format(bundle.getString("assets.count"), filteredAssets.size()));
        });

        searchBar.getChildren().addAll(searchField, countLabel, refreshButton);

        gridView = new GridView<>(filteredAssets);
        gridView.setCellFactory(grid -> new AssetGridCell());
        gridView.setCellWidth(CELL_WIDTH);
        gridView.setCellHeight(CELL_HEIGHT);
        gridView.setHorizontalCellSpacing(10);
        gridView.setVerticalCellSpacing(10);

        setTop(searchBar);
        setCenter(gridView);
    }

    private void loadAssets() {
        allAssets.clear();

        if (assetDirectory == null || !assetDirectory.exists()) {
            return;
        }

        Task<Void> loadTask = new Task<>() {
            @Override
            protected Void call() {
                scanDirectory(assetDirectory);
                return null;
            }
        };

        loadTask.setOnSucceeded(e -> filterAssets(searchField.getText()));

        new Thread(loadTask).start();
    }

    private void scanDirectory(File directory) {
        File[] files = directory.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isDirectory()) {
                scanDirectory(file);
            } else if (matchesExtension(file) && (validator == null || validator.test(file))) {
                javafx.application.Platform.runLater(() -> allAssets.add(file));
            }
        }
    }

    private boolean matchesExtension(File file) {
        if (fileExtension == null || fileExtension.isEmpty()) {
            return true;
        }

        String name = file.getName().toLowerCase();
        String ext = fileExtension.toLowerCase();

        if (!ext.startsWith(".")) {
            ext = "." + ext;
        }

        return name.endsWith(ext);
    }

    private void filterAssets(String query) {
        // Cancel previous filter task
        if (currentFilterTask != null && currentFilterTask.isRunning()) {
            currentFilterTask.cancel();
        }

        currentFilterTask = new Task<>() {
            @Override
            protected ObservableList<File> call() {
                ObservableList<File> result = FXCollections.observableArrayList();

                if (query == null || query.isEmpty()) {
                    result.addAll(allAssets);
                } else {
                    String lowerQuery = query.toLowerCase();

                    for (File asset : allAssets) {
                        if (isCancelled()) {
                            break;
                        }

                        if (asset.getName().toLowerCase().contains(lowerQuery)) {
                            result.add(asset);
                        }
                    }
                }

                return result;
            }
        };

        currentFilterTask.setOnSucceeded(e -> {
            filteredAssets.clear();
            filteredAssets.addAll(currentFilterTask.getValue());
        });

        imageLoadExecutor.submit(currentFilterTask);
    }

    private Image getPreview(File file) {
        return previewGenerator.apply(file);
    }

    public File getSelectedAsset() {
        return selectedAsset;
    }

    public void setSelectedAsset(File asset) {
        this.selectedAsset = asset;
    }

    public void setOnAssetSelected(Runnable callback) {
        this.onAssetSelected = callback;
    }

    public void setOnAssetDoubleClicked(Runnable callback) {
        this.onAssetDoubleClicked = callback;
    }

    private class AssetGridCell extends GridCell<File> {

        private final VBox container;
        private final ImageView imageView;
        private final Label nameLabel;
        private final Tooltip tooltip;
        private File currentFile;

        private Task<Image> currentLoadTask;

        public AssetGridCell() {
            container = new VBox(5);
            container.setAlignment(Pos.CENTER);
            container.setPadding(new Insets(5));

            imageView = new ImageView();
            imageView.setFitWidth(100);
            imageView.setFitHeight(100);
            imageView.setPreserveRatio(true);

            nameLabel = new Label();
            nameLabel.setMaxWidth(120);
            nameLabel.setTextAlignment(TextAlignment.CENTER);
            nameLabel.setAlignment(Pos.CENTER);
            nameLabel.setStyle("-fx-font-size: 12px;");

            tooltip = new Tooltip();

            container.getChildren().addAll(imageView, nameLabel);
            getStyleClass().add("list-cell");

            setTooltip(tooltip);

            setOnMouseClicked(event -> {
                if (selectedCell != null) {
                    selectedCell.pseudoClassStateChanged(PseudoClass.getPseudoClass("selected"), false);
                }
                if (currentFile != null) {
                    selectCell();

                    if (event.getClickCount() == 2 && onAssetDoubleClicked != null) {
                        onAssetDoubleClicked.run();
                    }
                }
            });
            setOnMouseEntered(event -> {
                pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            });
            setOnMouseExited(event -> {
                pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
            });
        }

        @Override
        protected void updateItem(File file, boolean empty) {
            super.updateItem(file, empty);

            if (currentLoadTask != null && currentLoadTask.isRunning()) {
                currentLoadTask.cancel();
            }

            currentFile = file;
            pseudoClassStateChanged(PseudoClass.getPseudoClass("selected"), false);

            if (empty || file == null) {
                setGraphic(null);
                container.setStyle("-fx-border-color: transparent; -fx-background-color: transparent;");
                return;
            }

            nameLabel.setText(file.getName());
            tooltip.setText(file.getName());

            loadPreviewAsync(file);

            setGraphic(container);
        }

        private void loadPreviewAsync(File file) {
            final File fileRef = file;

            currentLoadTask = new Task<>() {
                @Override
                protected Image call() {
                    try {
                        return getPreview(fileRef);
                    } catch (Exception e) {
                        log.error("Error loading preview for: " + fileRef.getName());
                        log.error(e);
                        return null;
                    }
                }
            };

            currentLoadTask.setOnSucceeded(e -> {
                if (currentFile == fileRef && !currentLoadTask.isCancelled()) {
                    Image loadedImage = currentLoadTask.getValue();
                    Platform.runLater(() -> {
                        if (loadedImage != null) {
                            imageView.setImage(loadedImage);
                        } else {
                            imageView.setImage(placeholderImage);
                        }
                    });
                }
            });

            currentLoadTask.setOnFailed(e -> {
                if (currentLoadTask.getException() != null) {
                    log.error(new RuntimeException(currentLoadTask.getException()));
                }
            });

            imageLoadExecutor.submit(currentLoadTask);
        }

        private void selectCell() {
            selectedAsset = currentFile;
            selectedCell = this;
            pseudoClassStateChanged(PseudoClass.getPseudoClass("selected"), true);

            if (onAssetSelected != null) {
                onAssetSelected.run();
            }
        }
    }
}
