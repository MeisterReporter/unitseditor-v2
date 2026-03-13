package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeType;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import net.npe.tga.TGAFile;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.editor.SidebarItem;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

public class MTDEditor extends BorderPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    private static final String ATLAS_FONT = "Consolas";

    // Overlay colors
    private static final Color OVERLAY_DEFAULT = Color.rgb(137, 180, 250, 0.25);
    private static final Color OVERLAY_SELECTED = Color.rgb(249, 226, 175, 0.55);
    private static final Color BORDER_DEFAULT = Color.rgb(137, 180, 250, 0.7);
    private static final Color BORDER_SELECTED = Color.rgb(249, 226, 175, 1.0);

    private final ArrayList<SidebarItem> sideBarItems = new ArrayList<>();
    private final ArrayList<Node> bottomBarItems = new ArrayList<>();

    // ─────────────
    // Components ──
    // ─────────────

    @FXML
    private Label entryCountLabel;
    @FXML
    private Button importButton;
    @FXML
    private Button deleteButton;
    @FXML
    private Button saveButton;
    @FXML
    private Button replaceButton;

    @FXML
    private TextField searchField;
    @FXML
    private ListView<MTDTableRecord> entryList;
    @FXML
    private Pane previewPane;
    private ImageView atlasView;
    @FXML
    private ScrollPane previewScroll;
    @FXML
    private Slider zoomSlider;
    @FXML
    private Label zoomLabel;
    @FXML
    private Label atlasInfoLabel;

    @FXML
    private Label nameLabel;
    @FXML
    private Label xLabel;
    @FXML
    private Label yLabel;
    @FXML
    private Label wLabel;
    @FXML
    private Label hLabel;
    @FXML
    private Label alphaLabel;
    @FXML
    private Pane entryPreviewPane;
    private ImageView entryPreviewView;

    private Label statusLabel;

    // ─────────────
    // Attributes ──
    // ─────────────

    private ResourceBundle bundle;

    private final CountDownLatch initState = new CountDownLatch(1);

    private MegaTextureDirectory megaTexture;
    private File currentMtdFile;
    private File currentTgaFile;

    private WritableImage atlasImage;
    private double zoom = 1.0;

    private final ObservableList<MTDTableRecord> entries = FXCollections.observableArrayList();
    private FilteredList<MTDTableRecord> filteredEntries;
    private MTDTableRecord selectedRecord = null;
    private boolean fileDirty = false;

    private final List<Consumer<Boolean>> unsavedListeners = new ArrayList<>();

    public MTDEditor() {
        loadFXML();
        initialize();
        initSideBar();
    }

    /**
     * Loads the Copilot FXML layout file and applies it to this BorderPane. The FXML is loaded with language-specific
     * resource bundles.
     *
     * @throws RuntimeException if the FXML file cannot be found or loaded
     */
    private void loadFXML() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/mtd_editor.fxml")
        );
        bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/mtd_editor",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(bundle);
        loader.setController(this);

        try {
            BorderPane root = loader.load();
            setTop(root.getTop());
            setCenter(root.getCenter());
            getStyleClass().setAll(root.getStyleClass());
            setStyle(root.getStyle());
            this.setMinWidth(350);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load Mtd_Editor.fxml", e);
        }
    }

    private void initialize() {
        setupAtlasView();
        setupList();
        setupZoom();
        setupButtons();
        setupAtlasListener();
        initSideBar();
        initBottomBar();
    }

    // ────────
    // Setup ──
    // ────────

    private void setupAtlasView() {
        atlasView = new ImageView();
        atlasView.setSmooth(false);
        atlasView.setPreserveRatio(true);
        previewPane.getChildren().add(atlasView);

        entryPreviewView = new ImageView();
        entryPreviewView.setSmooth(true);
        entryPreviewView.setPreserveRatio(true);
        entryPreviewView.fitWidthProperty().bind(entryPreviewPane.widthProperty());
        entryPreviewView.fitHeightProperty().bind(entryPreviewPane.heightProperty());
        entryPreviewPane.getChildren().add(entryPreviewView);
    }

    private void setupList() {
        searchField.textProperty().addListener((observable, oldValue, newValue) -> applyFilter());

        filteredEntries = new FilteredList<>(entries, p -> true);
        entryList.setItems(filteredEntries);
        entryList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(MTDTableRecord item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getName());
            }
        });

        entryList.getSelectionModel().selectedItemProperty().addListener((obs, old, newVal) -> {
            selectedRecord = newVal;
            updateDetailPanel(newVal);
            redrawAtlas();
            drawEntryPreview(newVal);
            deleteButton.setDisable(newVal == null);
            replaceButton.setDisable(newVal == null);
        });

        entryList.setContextMenu(createContextMenu());

        updateCountLabel();
    }

    private void setupZoom() {
        zoomSlider.valueProperty().addListener((obs, old, neu) -> {
            zoom = neu.doubleValue();
            zoomLabel.setText(Math.round(zoom * 100) + "%");
            redrawAtlas();
        });

        zoomLabel.setOnMouseClicked(evt -> zoomSlider.valueProperty().set(1.0));
    }

    private void setupButtons() {
        importButton.setOnAction(e -> onImportTexture(false));
        deleteButton.setOnAction(e -> onDeleteEntry());
        replaceButton.setOnAction(e -> onImportTexture(true));
        saveButton.setOnAction(e -> save());
    }

    private void setupAtlasListener() {
        // ──────────
        // Panning ──
        // ──────────
        final double[] dragStart = new double[2];
        previewPane.setOnMousePressed(event -> {
            if (event.isSecondaryButtonDown() || event.isMiddleButtonDown()) {
                dragStart[0] = event.getSceneX();
                dragStart[1] = event.getSceneY();
                previewPane.getChildren().forEach(n -> {
                    if (n instanceof Rectangle r) r.setCursor(null);
                });
                previewPane.setCursor(Cursor.MOVE);
            }
        });
        previewPane.setOnMouseDragged(event -> {
            if (event.isSecondaryButtonDown() || event.isMiddleButtonDown()) {
                double dx = event.getSceneX() - dragStart[0];
                double dy = event.getSceneY() - dragStart[1];

                double newH = previewScroll.getHvalue()
                        - dx / (previewPane.getWidth() - previewScroll.getViewportBounds().getWidth());
                double newV = previewScroll.getVvalue()
                        - dy / (previewPane.getHeight() - previewScroll.getViewportBounds().getHeight());

                previewScroll.setHvalue(Math.max(0, Math.min(1, newH)));
                previewScroll.setVvalue(Math.max(0, Math.min(1, newV)));

                dragStart[0] = event.getSceneX();
                dragStart[1] = event.getSceneY();
                previewPane.setCursor(Cursor.MOVE);
            }
        });
        previewPane.setOnMouseReleased(event -> {
            previewPane.getChildren().forEach(n -> {
                if (n instanceof Rectangle r) r.setCursor(Cursor.HAND);
            });
            previewPane.setCursor(Cursor.DEFAULT);
        });

        // ───────────────────────────
        // Click on Image to select ──
        // ───────────────────────────
        previewPane.setOnMouseClicked(event -> {
            if (atlasImage == null || event.getButton() != MouseButton.PRIMARY) return;

            double atlasX = event.getX() / zoom;
            double atlasY = event.getY() / zoom;

            MTDTableRecord hit = null;
            for (MTDTableRecord rec : entries) {
                if (atlasX >= rec.getXPosition()
                        && atlasY >= rec.getYPosition()
                        && atlasX <= rec.getXPosition() + rec.getXExtend()
                        && atlasY <= rec.getYPosition() + rec.getYExtend()) {
                    hit = rec;
                }
            }

            if (hit != null) {
                entryList.getSelectionModel().select(hit);
                entryList.scrollTo(hit);
            }
        });
    }

    // ────────────────────
    // Side + Bottom Bar ──
    // ────────────────────

    private void initSideBar() {

    }

    private void initBottomBar() {
        statusLabel = new Label(bundle.getString("status.no_file"));
        bottomBarItems.add(statusLabel);
    }

    // ──────────────────
    // Atlas Rendering ──
    // ──────────────────

    private void refreshAtlasImage() {
        try {
            BufferedImage buf = megaTexture.getTexture().getImage(0, 0,
                    megaTexture.getTexture().getWidth(), megaTexture.getTexture().getHeight());
            if (buf == null) return;
            atlasImage = bufferedToWritable(buf);
            atlasView.setImage(atlasImage);

            int w = buf.getWidth(), h = buf.getHeight();
            atlasInfoLabel.setText("%d × %d px".formatted(w, h));

            redrawAtlas();
        } catch (Exception e) {
            log.error("Failed to render atlas: " + e.getMessage());
        }
    }

    private void redrawAtlas() {
        if (atlasImage == null) return;

        double imgW = atlasImage.getWidth();
        double imgH = atlasImage.getHeight();
        if (imgW <= 0 || imgH <= 0) return;

        double w = imgW * zoom;
        double h = imgH * zoom;

        // ImageView handles scaling – no Canvas resize, no Prism RTTexture issues
        atlasView.setFitWidth(w);
        atlasView.setFitHeight(h);
        previewPane.setMinSize(w, h);
        previewPane.setPrefSize(w, h);

        // Rebuild overlay rectangles
        previewPane.getChildren().clear();
        previewPane.getChildren().add(atlasView);

        for (MTDTableRecord rec : entries) {
            boolean selected = rec == selectedRecord;

            Rectangle rect = new Rectangle(
                    rec.getXPosition() * zoom,
                    rec.getYPosition() * zoom,
                    rec.getXExtend() * zoom,
                    rec.getYExtend() * zoom
            );
            rect.setFill(selected ? OVERLAY_SELECTED : OVERLAY_DEFAULT);
            rect.setStroke(selected ? BORDER_SELECTED : BORDER_DEFAULT);
            rect.setStrokeWidth(selected ? 2.0 : 1.0);
            rect.setStrokeType(StrokeType.INSIDE);
            rect.setCursor(Cursor.HAND); // If mouse is over an image, the curser should
            // be a pointer indicating the image can be clicked

            if (rec.getXExtend() * zoom > 40 && rec.getYExtend() * zoom > 14) {
                Text label = new Text(
                        rec.getXPosition() * zoom + 3,
                        rec.getYPosition() * zoom + 12,
                        rec.getName()
                );
                label.setFont(Font.font(ATLAS_FONT, 10));
                label.setFill(selected ? Color.rgb(249, 226, 175) : Color.rgb(137, 180, 250));
                previewPane.getChildren().add(label);
            }

            previewPane.getChildren().add(rect);
        }

        // Scroll to selected entry
        if (selectedRecord != null) {
            double normX = (selectedRecord.getXPosition() * zoom) / w;
            double normY = (selectedRecord.getYPosition() * zoom) / h;
            previewScroll.setHvalue(Math.min(1.0, normX));
            previewScroll.setVvalue(Math.min(1.0, normY));
        }
    }

    // ───────────────
    // Detail Panel ──
    // ───────────────

    private void drawEntryPreview(MTDTableRecord rec) {
        if (rec == null || atlasImage == null) {
            entryPreviewView.setImage(null);
            return;
        }
        try {
            WritableImage crop = new WritableImage(
                    atlasImage.getPixelReader(),
                    rec.getXPosition(), rec.getYPosition(),
                    rec.getXExtend(), rec.getYExtend()
            );
            entryPreviewView.setImage(crop);
        } catch (Exception e) {
            log.warning("Could not draw entry preview: " + e.getMessage());
        }
    }

    private void updateDetailPanel(MTDTableRecord rec) {
        if (rec == null) {
            nameLabel.setText("–");
            xLabel.setText("–");
            yLabel.setText("–");
            wLabel.setText("–");
            hLabel.setText("–");
            alphaLabel.setText("–");
            return;
        }
        nameLabel.setText(rec.getName());
        xLabel.setText(String.valueOf(rec.getXPosition()));
        yLabel.setText(String.valueOf(rec.getYPosition()));
        wLabel.setText(rec.getXExtend() + " px");
        hLabel.setText(rec.getYExtend() + " px");
        alphaLabel.setText(rec.isAlpha() ? bundle.getString("yes") : bundle.getString("no"));
    }

    // ─────────
    // Import ──
    // ─────────

    private void onImportTexture(boolean replace) {
        // TODO: Replace with custom variant to allow theming and more control
        FileChooser chooser = new FileChooser();
        chooser.setTitle(replace ? bundle.getString("button.replace_texture")
                : bundle.getString("button.import_texture"));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(bundle.getString("image_files"), "*.tga", "*.TGA")
        );

        File file = chooser.showOpenDialog(null);
        if (file == null) return;

        // If replacing, use selected entry's key; otherwise ask for new key
        String key;
        if (replace && selectedRecord != null) {
            key = selectedRecord.getName();
        } else {
            HBox hbox = new HBox(8);
            hbox.setPadding(new Insets(16));
            TextField field = new TextField();
            field.setText(file.getName().toUpperCase());
            hbox.getChildren().addAll(new Label(bundle.getString("dialog.import.content")), field);
            Alert keyDialog = new DialogBuilder()
                    .setTitle(bundle.getString("dialog.import.title"))
                    .setHeaderText(bundle.getString("dialog.import.header"))
                    .setContent(hbox)
                    .setOwner(getScene().getWindow())
                    .build();
            keyDialog.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            Optional<ButtonType> result = keyDialog.showAndWait();
            if (result.isEmpty() || result.get().equals(ButtonType.CANCEL)) return;
            key = field.getText().trim();
            if (key.isBlank()) key = file.getName().toUpperCase();
            if (!key.toUpperCase().endsWith(".TGA")) key += ".TGA";
        }

        try {
            setStatus(bundle.getString("status.importing").formatted(file.getName()));
            TGAFile tgaFile = new TGAFile(file);
            BufferedImage image = tgaFile.getImage(0, 0, tgaFile.getWidth(), tgaFile.getHeight());
            if (image == null) throw new Exception("Unsupported image format: %s".formatted(file.getName()));

            setCursor(Cursor.WAIT);
            previewPane.getChildren().forEach(n -> {
                if (n instanceof Rectangle r) r.setCursor(null);
            });

            final String finalKey = key;
            new Thread(() -> {
                megaTexture.addTexture(finalKey, image);

                Platform.runLater(() -> {
                    // Rebuild entry list
                    entries.clear();
                    entries.addAll(megaTexture.getTextureDirectory().getRecords());

                    applyFilter();

                    refreshAtlasImage();
                    updateCountLabel();
                    markFileDirty();
                    setStatus(bundle.getString("status.imported")
                            .formatted(file.getName(), tgaFile.getWidth(), tgaFile.getHeight()));
                    // Re-select or select new
                    entries.stream().filter(r -> r.getName().equals(finalKey))
                            .findFirst().ifPresent(r -> {
                                entryList.getSelectionModel().select(r);
                                entryList.scrollTo(r);
                                log.message("Selected entry: " + r.getName());
                            });

                    setCursor(Cursor.DEFAULT);
                });
            }).start();
        } catch (Exception e) {
            log.error(e);
            showError(bundle.getString("error.import_failed").formatted(e.getMessage()));
        }
    }

    // ─────────
    // Delete ──
    // ─────────

    private void onDeleteEntry() {
        if (selectedRecord == null) return;

        Alert dialog = new DialogBuilder()
                .setAlertType(Alert.AlertType.CONFIRMATION)
                .setTitle(bundle.getString("dialog.delete.title"))
                .setHeaderText(bundle.getString("dialog.delete.header").formatted(selectedRecord.getName()))
                .setContentText(bundle.getString("dialog.delete.content"))
                .build();
        dialog.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                String name = selectedRecord.getName();
                int idx = megaTexture.getTextureDirectory().getKeys().indexOf(name);
                if (idx >= 0) {
                    megaTexture.getTextureDirectory().removeRecord(idx);
                }
                entries.remove(selectedRecord);
                selectedRecord = null;
                applyFilter();
                updateCountLabel();
                refreshAtlasImage();
                updateDetailPanel(null);
                drawEntryPreview(null);
                markFileDirty();
                setStatus(bundle.getString("status.deleted").formatted(name));
            }
        });
    }

    // ───────
    // Copy ──
    // ───────

    private void onCopyEntry() {
        if (selectedRecord == null) return;
        // Lookup entry
        BufferedImage image = megaTexture.getTexture(selectedRecord.getName());
        if (image == null) return;
        // Copy to clipboard
        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putImage(bufferedToWritable(image));
        clipboard.setContent(content);
        // Notify using Notifications that the copy operation was successful
        NotificationManager.getInstance().show(
                new Notification(
                        bundle.getString("notification.image_copied.title"),
                        bundle.getString("notification.image_copied.content").formatted(selectedRecord.getName())
                )
        );
    }

    // ──────────
    // Helpers ──
    // ──────────

    private ContextMenu createContextMenu() {
        ContextMenu contextMenu = new ContextMenu();

        MenuItem copyItem = new MenuItem(bundle.getString("menu.copy"));
        copyItem.setOnAction(event -> onCopyEntry());
        MenuItem deleteItem = new MenuItem(bundle.getString("menu.delete"));
        deleteItem.setOnAction(event -> onDeleteEntry());

        contextMenu.getItems().addAll(copyItem, deleteItem);

        return contextMenu;
    }

    private void applyFilter() {
        String query = searchField.getText().trim().toLowerCase();

        filteredEntries.setPredicate(entry -> {
            if (query.isEmpty()) return true;
            return entry.getName().toLowerCase().contains(query);
        });

        updateCountLabel();
    }

    private WritableImage bufferedToWritable(BufferedImage buf) {
        WritableImage img = new WritableImage(buf.getWidth(), buf.getHeight());
        PixelWriter pw = img.getPixelWriter();
        for (int y = 0; y < buf.getHeight(); y++) {
            for (int x = 0; x < buf.getWidth(); x++) {
                pw.setArgb(x, y, buf.getRGB(x, y));
            }
        }
        return img;
    }

    private void markFileDirty() {
        fileDirty = true;
        unsavedListeners.forEach(l -> l.accept(true));
    }

    private void updateCountLabel() {
        int shown = filteredEntries.size();
        int total = entries.size();
        entryCountLabel.setText(shown == total
                ? bundle.getString("entry_count").formatted(total)
                : bundle.getString("entry_count.filtered").formatted(shown, total)
        );
    }

    private void setStatus(String msg) {
        Platform.runLater(() -> statusLabel.setText(msg));
    }

    private void showError(String msg) {
        Alert alert = new DialogBuilder()
                .setAlertType(Alert.AlertType.ERROR)
                .setTitle(bundle.getString("name"))
                .setContentText(msg)
                .build();
        alert.showAndWait();
    }

    // ─────────
    // Editor ──
    // ─────────

    @Override
    public void loadFile(File file) {
        this.currentMtdFile = file;
        this.currentTgaFile = FileUtil.findSubFile(file.getParentFile(),
                "%s.tga".formatted(file.getName().split("\\.")[0]));

        ProgressNotification notification = ProgressNotificationManager.getInstance().createNotification(
                UUID.randomUUID().toString(),
                bundle.getString("notification.load").formatted(file.getName())
        );
        notification.setIndeterminate(true);

        setStatus(bundle.getString("status.loading").formatted(file.getName()));
        new Thread(() -> {
            megaTexture = new MegaTextureDirectory(currentMtdFile, currentTgaFile);

            if (megaTexture.getTextureDirectory() == null) {
                setStatus(bundle.getString("error.load_failed"));
                Platform.runLater(() ->
                        ProgressNotificationManager.getInstance().removeNotification(notification.getId()));
                return;
            }

            Platform.runLater(() -> {
                // Build atlas image from TGA
                refreshAtlasImage();

                // Populate list
                entries.clear();
                entries.addAll(megaTexture.getTextureDirectory().getRecords());
                applyFilter();
                // Redraw atlas
                redrawAtlas();

                fileDirty = false;
                updateCountLabel();
                setStatus(bundle.getString("status.loaded").formatted(file.getName(), entries.size()));
                notification.setCompleted(true);
                ProgressNotificationManager.getInstance().removeNotification(notification.getId());
                initState.countDown();
            });
        }, "mtd-load-thread").start();
    }

    @Override
    public void save() {
        if (megaTexture == null) return;

        ProgressNotification notification = ProgressNotificationManager.getInstance().createNotification(
                UUID.randomUUID().toString(),
                bundle.getString("notification.save").formatted(currentMtdFile.getName())
        );
        notification.setIndeterminate(true);

        setStatus(bundle.getString("status.saving"));
        new Thread(() -> {
            try {
                megaTexture.saveFiles(currentMtdFile, currentTgaFile);
                Platform.runLater(() -> {
                    fileDirty = false;
                    unsavedListeners.forEach(l -> l.accept(false));
                    setStatus(bundle.getString("status.saved").formatted(currentMtdFile.getName()));
                });
            } catch (Exception e) {
                log.error(e);
                Platform.runLater(() -> showError("Save failed: " + e.getMessage()));
            }
            Platform.runLater(() -> {
                saveButton.setDisable(false);
                ProgressNotificationManager.getInstance().removeNotification(notification.getId());
            });
        }, "mtd-saving-thread").start();
    }

    @Override
    public void saveAs(File file) {
        currentMtdFile = file;
        currentTgaFile = FileUtil.findSubFile(file.getParentFile(), "%s.tga".formatted(file.getName().split("\\.")[0]));
        save();
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return fileDirty;
    }

    @Override
    public File getCurrentFile() {
        return currentMtdFile;
    }

    @Override
    public void dispose() {
        // Nothing to do
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        if (destination.is(String.class)) {
            final String key = (String) destination.get();
            new Thread(() -> {
                try {
                    initState.await();
                } catch (InterruptedException e) {
                    log.error(e);
                    return;
                }
                Platform.runLater(() -> {
                    MTDTableRecord record = entries.stream()
                            .filter(r -> r.getName().equals(key))
                            .findFirst()
                            .orElse(null);
                    if (record != null) {
                        entryList.getSelectionModel().select(record);
                        entryList.scrollTo(record);
                    }
                });
            }).start();
        }
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        unsavedListeners.add(listener);
    }

    @Override
    public SidebarItem[] sidebarItems() {
        return sideBarItems.toArray(SidebarItem[]::new);
    }

    @Override
    public Node[] bottomBarItems() {
        return bottomBarItems.toArray(Node[]::new);
    }
}
