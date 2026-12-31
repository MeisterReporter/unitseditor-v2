package org.rawedit.unitseditor.components.editors;

import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import net.npe.tga.TGAFile;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.ImageCanvas;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureContainer;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFormat;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Editor for texture atlases ({@code .mtd} with the {@code .tga} of the same name): the list of all images, the atlas
 * and the selected image in the side panel. Images can be imported by dropping files onto the editor.
 */
public class MTDEditor extends AssetEditor<MegaTextureDirectory> {

    private static final Color FRAME = Color.web("#548AF7", 0.55);
    private static final Color FRAME_SELECTED = Color.web("#EAC26D");
    private static final Color FILL_SELECTED = Color.web("#EAC26D", 0.2);
    private static final Color FRAME_HOVERED = Color.web("#FFFFFF", 0.8);

    private final ObservableList<MTDTableRecord> records = FXCollections.observableArrayList();
    private final FilteredList<MTDTableRecord> filtered = new FilteredList<>(records);
    private final ListView<MTDTableRecord> list = new ListView<>(new SortedList<>(filtered,
            (first, second) -> first.name().compareToIgnoreCase(second.name())));
    private final TextField searchField = new TextField();
    private final Label countLabel = new Label();
    private final PauseTransition searchDelay = new PauseTransition(Duration.millis(150));

    private final ImageCanvas canvas = new ImageCanvas();
    private final ImageCanvas preview = new ImageCanvas();
    private final ToggleButton framesToggle;
    private final Tooltip hoverTooltip = new Tooltip();

    private final Label selectionHint;
    private final VBox entrySection;
    private final VBox entryActions;
    private final VBox multipleSection;
    private final Label multipleLabel = EditorUi.hint("");
    private final TextField nameField = new TextField();
    private final Label nameHint = EditorUi.hint("");
    private final Label sizeValue;
    private final Label positionValue;
    private final Label atlasValue;
    private final Label entriesValue;

    private MegaTextureDirectory atlas;
    private MTDTableRecord hovered;
    private boolean updating = false;

    public MTDEditor() {
        super("mtd_editor", true);
        framesToggle = EditorUi.iconToggle("grid_on", text("frames"));
        framesToggle.setSelected(true);
        framesToggle.selectedProperty().addListener((obs, old, value) -> canvas.repaint());
        Button importButton = EditorUi.iconButton("add", text("import"), this::importImages);
        importButton.disableProperty().bind(busyProperty());
        toolbar.getChildren().addAll(importButton, EditorUi.separator(),
                EditorUi.iconButton("editor/zoom_out", text("zoom_out"), () -> canvas.zoomBy(0.8)),
                EditorUi.iconButton("editor/zoom_in", text("zoom_in"), () -> canvas.zoomBy(1.25)),
                EditorUi.textButton("1:1", text("zoom_original"), () -> canvas.setZoom(1)),
                EditorUi.iconButton("editor/fit", text("zoom_fit"), canvas::fit),
                framesToggle);

        // List of the images
        searchField.setPromptText(text("search"));
        searchField.getStyleClass().add("search-field");
        HBox.setHgrow(searchField, Priority.ALWAYS);
        searchDelay.setOnFinished(event -> applyFilter());
        searchField.textProperty().addListener((obs, old, value) -> searchDelay.playFromStart());
        countLabel.getStyleClass().add("small");
        countLabel.setMinWidth(Label.USE_PREF_SIZE);
        HBox searchBar = new HBox(8, searchField, countLabel);
        searchBar.getStyleClass().add("editor-toolbar");
        searchBar.setPadding(new Insets(4, 8, 4, 8));
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(MTDTableRecord item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name());
                // Long names are shortened instead of a horizontal scroll bar
                setPrefWidth(0);
                setTooltip(empty || item == null || item.name().length() < 24 ? null : new Tooltip(item.name()));
            }
        });
        list.setFixedCellSize(26);
        list.setPlaceholder(new Label(text("no_entries")));
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        list.getSelectionModel().getSelectedItems().addListener(
                (ListChangeListener<MTDTableRecord>) change -> {
                    if (!updating) showSelection(true);
                });
        BorderPane listPane = new BorderPane(list);
        listPane.setTop(searchBar);
        listPane.setMinWidth(180);
        SplitPane split = new SplitPane(listPane, canvas);
        SplitPane.setResizableWithParent(listPane, false);
        split.setDividerPositions(0.26);
        content.getChildren().add(split);

        // Atlas
        canvas.setOverlayPainter(this::paintFrames);
        canvas.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.isStillSincePress()) {
                MTDTableRecord record = recordAt(event.getX(), event.getY());
                if (record != null) select(record, false);
            }
        });
        canvas.addEventHandler(MouseEvent.MOUSE_MOVED, event -> {
            MTDTableRecord record = recordAt(event.getX(), event.getY());
            if (record != hovered) {
                hovered = record;
                canvas.repaint();
                if (record != null) {
                    hoverTooltip.setText(record.name());
                    Tooltip.install(canvas, hoverTooltip);
                } else {
                    Tooltip.uninstall(canvas, hoverTooltip);
                }
            }
        });
        canvas.addEventHandler(MouseEvent.MOUSE_EXITED, event -> {
            hovered = null;
            canvas.repaint();
        });

        // Selected image
        preview.setPrefHeight(150);
        preview.setMinHeight(150);
        preview.setMouseTransparent(true);
        nameHint.getStyleClass().add("warning");
        EditorUi.setShown(nameHint, false);
        nameField.setOnAction(event -> rename());
        nameField.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) rename();
        });
        nameField.textProperty().addListener((obs, old, name) -> {
            if (!updating) checkName(name);
        });
        GridPane info = EditorUi.fields();
        EditorUi.addField(info, text("name"), nameField);
        sizeValue = EditorUi.addValue(info, text("size"));
        positionValue = EditorUi.addValue(info, text("position"));
        entrySection = EditorUi.section(text("entry"), preview, info, nameHint);
        entryActions = EditorUi.section(text("actions"),
                EditorUi.actionButton("replace_image", text("replace"), this::replace),
                EditorUi.actionButton("editor/export", text("export"), this::exportImage),
                EditorUi.actionButton("content_copy", text("copy"), this::copy),
                EditorUi.actionButton("delete", text("delete"), this::delete));
        multipleSection = EditorUi.section(text("selection"), multipleLabel,
                EditorUi.actionButton("editor/export", text("export_all"), this::exportSelected),
                EditorUi.actionButton("delete", text("delete"), this::delete));
        entryActions.disableProperty().bind(busyProperty());
        multipleSection.disableProperty().bind(busyProperty());
        selectionHint = EditorUi.hint(text("no_selection"));
        VBox.setMargin(selectionHint, new Insets(12, 14, 12, 14));
        GridPane atlasInfo = EditorUi.fields();
        atlasValue = EditorUi.addValue(atlasInfo, text("size"));
        entriesValue = EditorUi.addValue(atlasInfo, text("entries"));
        VBox atlasSection = EditorUi.section(text("atlas"), atlasInfo);
        atlasSection.getStyleClass().add("last");
        sidePanel.getChildren().addAll(selectionHint, entrySection, entryActions, multipleSection, atlasSection);

        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            boolean typing = event.getTarget() instanceof TextField;
            if (event.isShortcutDown() && event.getCode() == KeyCode.F) {
                find(false);
            } else if (event.getCode() == KeyCode.DELETE && !typing) {
                delete();
            } else if (event.isShortcutDown() && event.getCode() == KeyCode.C && !typing) {
                copy();
            } else {
                return;
            }
            event.consume();
        });
        addEventHandler(DragEvent.DRAG_OVER, event -> {
            if (event.getDragboard().getFiles().stream().anyMatch(MTDEditor::isImage) && !busyProperty().get()) {
                event.acceptTransferModes(TransferMode.COPY);
                event.consume();
            }
        });
        addEventHandler(DragEvent.DRAG_DROPPED, event -> {
            importImages(event.getDragboard().getFiles().stream().filter(MTDEditor::isImage).toList());
            event.setDropCompleted(true);
            event.consume();
        });
        finishLayout();
        showSelection(false);
    }

    private static boolean isImage(File file) {
        return TextureContainer.byName(file.getName()) != null;
    }

    // ----------
    // Content --
    // ----------

    @Override
    public boolean canFind(boolean replace) {
        return !replace;
    }

    @Override
    public void find(boolean replace) {
        searchField.requestFocus();
        searchField.selectAll();
    }

    @Override
    protected MegaTextureDirectory read(byte[] data, String fileName) throws IOException {
        File mtd = getCurrentFile();
        if (mtd == null) {
            throw new IOException(text("no_texture", fileName));
        }
        File texture = textureOf(mtd);
        if (!texture.isFile()) {
            throw new FileNotFoundException(text("no_texture", texture.getName()));
        }
        if (Instance.project != null) {
            Backup.backupFiles(new File(System.getProperty("user.home"), "/.ue/Backup/MTD/"),
                    SettingsManager.getInstance().getProject(ProjectSettings.class)
                            .getInt(ProjectSettings.KEY_MTD_BACKUPS), mtd, texture);
        }
        return new MegaTextureDirectory(data, Files.readAllBytes(texture.toPath()));
    }

    /**
     * The texture of an atlas: the file with the same name and the extension {@code .tga}, whatever its case.
     */
    private static File textureOf(File mtd) {
        String name = mtd.getName().substring(0, mtd.getName().lastIndexOf('.')) + ".tga";
        File[] matches = mtd.getAbsoluteFile().getParentFile()
                .listFiles((folder, each) -> each.equalsIgnoreCase(name));
        return matches == null || matches.length == 0 ? new File(mtd.getAbsoluteFile().getParentFile(), name)
                : matches[0];
    }

    @Override
    protected void show(MegaTextureDirectory atlas) {
        this.atlas = atlas;
        refresh(null);
    }

    /**
     * Shows the current state of the atlas.
     */
    private void refresh(MTDTableRecord selected) {
        TGAFile texture = atlas.getTexture();
        updating = true;
        records.setAll(atlas.getTextureDirectory().getRecords());
        list.getSelectionModel().clearSelection();
        updating = false;
        canvas.setImage(texture.toTextureImage());
        atlasValue.setText("%d × %d".formatted(texture.getWidth(), texture.getHeight()));
        entriesValue.setText(String.valueOf(records.size()));
        updateCount();
        if (selected != null) {
            select(selected, true);
        } else {
            showSelection(false);
        }
    }

    @Override
    protected byte[] write() {
        return atlas.getTextureDirectory().getBytes();
    }

    @Override
    protected void writeFiles(File target) throws IOException {
        // The texture first: if it fails, the table still fits to it
        atlas.getTexture().saveToFile(textureOf(target));
        Files.write(target.toPath(), write());
    }

    @Override
    public void save() {
        rename();
        super.save();
    }

    @Override
    protected void onSaved(File target) {
        MegaTextureDirectory shared = Instance.getMegaTextureDirectory();
        if (shared != null) {
            runQuietly(() -> {
                shared.reload(target);
                return target;
            }, file -> {
            });
        }
    }

    @Override
    protected void navigate(EditorDestination<?> destination) {
        if (destination.is(String.class)) {
            MTDTableRecord record = atlas.getTextureDirectory().getRecord((String) destination.get());
            if (record != null) {
                select(record, true);
            }
        }
    }

    // ------------
    // Selection --
    // ------------

    private void applyFilter() {
        String search = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<MTDTableRecord> selected = selection();
        updating = true;
        filtered.setPredicate(search.isEmpty() ? null
                : record -> record.name().toLowerCase(Locale.ROOT).contains(search));
        list.getSelectionModel().clearSelection();
        selected.forEach(record -> list.getSelectionModel().select(record));
        updating = false;
        updateCount();
        showSelection(false);
    }

    private void updateCount() {
        countLabel.setText(filtered.size() == records.size() ? String.valueOf(records.size())
                : filtered.size() + " / " + records.size());
    }

    private List<MTDTableRecord> selection() {
        List<MTDTableRecord> selected = new ArrayList<>(list.getSelectionModel().getSelectedItems());
        selected.removeIf(Objects::isNull);
        return selected;
    }

    private void select(MTDTableRecord record, boolean reveal) {
        if (!filtered.contains(record)) {
            searchField.clear();
            searchDelay.stop();
            filtered.setPredicate(null);
            updateCount();
        }
        updating = true;
        list.getSelectionModel().clearSelection();
        list.getSelectionModel().select(record);
        updating = false;
        list.scrollTo(Math.max(0, list.getItems().indexOf(record) - 4));
        showSelection(reveal);
    }

    private void showSelection(boolean reveal) {
        List<MTDTableRecord> selected = selection();
        EditorUi.setShown(selectionHint, selected.isEmpty());
        EditorUi.setShown(entrySection, selected.size() == 1);
        EditorUi.setShown(entryActions, selected.size() == 1);
        EditorUi.setShown(multipleSection, selected.size() > 1);
        if (selected.size() == 1) {
            MTDTableRecord record = selected.getFirst();
            updating = true;
            nameField.setText(record.name());
            updating = false;
            nameField.setUserData(record);
            EditorUi.setShown(nameHint, false);
            sizeValue.setText("%d × %d".formatted(record.xExtend(), record.yExtend()));
            positionValue.setText("%d, %d".formatted(record.xPosition(), record.yPosition()));
            preview.setImage(image(record));
            if (reveal) {
                canvas.reveal(record.xPosition(), record.yPosition(), record.xExtend(), record.yExtend());
            }
        } else {
            multipleLabel.setText(text("selected", selected.size()));
        }
        canvas.repaint();
    }

    private TextureImage image(MTDTableRecord record) {
        int width = Math.max(1, record.xExtend());
        int height = Math.max(1, record.yExtend());
        return new TextureImage(width, height,
                atlas.getTexture().getPixels(record.xPosition(), record.yPosition(), width, height));
    }

    private MTDTableRecord recordAt(double x, double y) {
        Point2D point = canvas.toImage(x, y);
        MTDTableRecord found = null;
        for (MTDTableRecord record : records) {
            // The smallest one if several contain the position
            if (point.getX() >= record.xPosition() && point.getX() < record.xPosition() + record.xExtend()
                    && point.getY() >= record.yPosition() && point.getY() < record.yPosition() + record.yExtend()
                    && (found == null || record.xExtend() * record.yExtend() < found.xExtend() * found.yExtend())) {
                found = record;
            }
        }
        return found;
    }

    private void paintFrames(GraphicsContext graphics) {
        graphics.setLineWidth(1);
        if (framesToggle.isSelected()) {
            graphics.setStroke(FRAME);
            records.forEach(record -> paintFrame(graphics, record, false));
        }
        if (hovered != null) {
            graphics.setStroke(FRAME_HOVERED);
            paintFrame(graphics, hovered, false);
        }
        graphics.setStroke(FRAME_SELECTED);
        graphics.setFill(FILL_SELECTED);
        graphics.setLineWidth(2);
        selection().forEach(record -> paintFrame(graphics, record, true));
    }

    private void paintFrame(GraphicsContext graphics, MTDTableRecord record, boolean fill) {
        Point2D from = canvas.toView(record.xPosition(), record.yPosition());
        Point2D to = canvas.toView(record.xPosition() + record.xExtend(), record.yPosition() + record.yExtend());
        if (to.getX() < 0 || to.getY() < 0 || from.getX() > canvas.getWidth() || from.getY() > canvas.getHeight()) {
            return;
        }
        double x = Math.floor(from.getX()) + 0.5;
        double y = Math.floor(from.getY()) + 0.5;
        double width = Math.max(1, to.getX() - from.getX() - 1);
        double height = Math.max(1, to.getY() - from.getY() - 1);
        if (fill) {
            graphics.fillRect(x, y, width, height);
        }
        graphics.strokeRect(x, y, width, height);
    }

    // --------
    // Edits --
    // --------

    /** A change of the atlas; null if nothing was changed. */
    private interface AtlasEdit {
        List<MegaTextureDirectory.Change> apply() throws IOException;
    }

    /**
     * Changes the atlas in the background, because searching for a free place in a large one takes a moment.
     *
     * @param selected name of the image to select afterwards, null for none
     */
    private void edit(AtlasEdit edit, String selected, String status) {
        runInBackground(edit::apply, changes -> {
            if (changes.isEmpty()) return;
            Runnable select = () -> refresh(atlas.getTextureDirectory().getRecord(selected));
            select.run();
            setStatus(status);
            pushEdit(Edit.of(() -> {
                changes.reversed().forEach(MegaTextureDirectory.Change::undo);
                select.run();
            }, () -> {
                changes.forEach(MegaTextureDirectory.Change::redo);
                select.run();
            }));
        });
    }

    private boolean checkName(String name) {
        MTDTableRecord record = (MTDTableRecord) nameField.getUserData();
        MTDTableRecord other = atlas.getTextureDirectory().getRecord(name);
        String problem = !MTDTableRecord.isValidName(name) ? text("name.invalid", MTDTableRecord.NAME_LENGTH - 1)
                : other != null && !other.equals(record) && !name.equalsIgnoreCase(record.name())
                ? text("name.exists") : null;
        nameHint.setText(problem);
        EditorUi.setShown(nameHint, problem != null);
        return problem == null;
    }

    private void rename() {
        if (!(nameField.getUserData() instanceof MTDTableRecord record) || !records.contains(record)) {
            return;
        }
        String name = nameField.getText().trim();
        if (name.equals(record.name())) {
            return;
        }
        if (!checkName(name)) {
            updating = true;
            nameField.setText(record.name());
            updating = false;
            return;
        }
        nameField.setUserData(null);
        // Directly, so that it is done when the file is saved next
        MegaTextureDirectory.Change change = atlas.renameTexture(record, name);
        refresh(atlas.getTextureDirectory().getRecord(name));
        pushEdit(Edit.of(() -> {
            change.undo();
            refresh(atlas.getTextureDirectory().getRecord(record.name()));
        }, () -> {
            change.redo();
            refresh(atlas.getTextureDirectory().getRecord(name));
        }));
    }

    private void importImages() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(text("import"));
        chooser.getExtensionFilters().add(imageFilter());
        List<File> files = chooser.showOpenMultipleDialog(getScene().getWindow());
        if (files != null) {
            importImages(files);
        }
    }

    private FileChooser.ExtensionFilter imageFilter() {
        return filter(text("image_files"), "tga", "png", "dds", "jpg", "jpeg", "bmp");
    }

    /**
     * Adds images under their file names; images of the same name are replaced.
     */
    public void importImages(List<File> files) {
        if (files.isEmpty() || atlas == null) {
            return;
        }
        Map<String, File> names = new LinkedHashMap<>();
        for (File file : files) {
            // The game uses names with the extension .tga, whatever the type of the source is
            String name = file.getName().substring(0, file.getName().lastIndexOf('.')) + ".tga";
            if (!MTDTableRecord.isValidName(name)) {
                setStatus(text("name.invalid", MTDTableRecord.NAME_LENGTH - 1) + " " + name);
                return;
            }
            names.put(name, file);
        }
        edit(() -> {
            Map<String, TextureImage> images = new LinkedHashMap<>();
            for (Map.Entry<String, File> entry : names.entrySet()) {
                images.put(entry.getKey(), TextureFile.read(Files.readAllBytes(entry.getValue().toPath())).image());
            }
            return add(images);
        }, names.keySet().iterator().next(), text("imported", names.size()));
    }

    /**
     * Adds images one after another; if one fails, all are removed again.
     */
    private List<MegaTextureDirectory.Change> add(Map<String, TextureImage> images) {
        List<MegaTextureDirectory.Change> changes = new ArrayList<>();
        try {
            images.forEach((name, image) -> changes.add(atlas.addTexture(name, image)));
        } catch (RuntimeException e) {
            changes.reversed().forEach(MegaTextureDirectory.Change::undo);
            throw e;
        }
        return changes;
    }

    private void replace() {
        File file = chooseOpenFile(text("replace"), imageFilter());
        if (file != null && selection().size() == 1) {
            String name = selection().getFirst().name();
            edit(() -> add(Map.of(name, TextureFile.read(Files.readAllBytes(file.toPath())).image())), name,
                    text("replaced", name));
        }
    }

    private void delete() {
        List<MTDTableRecord> selected = selection();
        if (!selected.isEmpty() && !busyProperty().get()) {
            edit(() -> List.of(atlas.removeTextures(selected)), null, text("deleted", selected.size()));
        }
    }

    // ---------
    // Export --
    // ---------

    private static byte[] encode(TextureImage image, String fileName) throws IOException {
        TextureContainer type = TextureContainer.byName(fileName);
        return TextureFile.write(image, new TextureFile.WriteOptions(type == null ? TextureContainer.PNG : type,
                TextureFormat.ARGB8, false));
    }

    private static String withoutExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private void exportImage() {
        MTDTableRecord record = selection().getFirst();
        File target = chooseSaveFile(text("export"), withoutExtension(record.name()), "png",
                filter("PNG", "png"), filter("TGA", "tga"));
        if (target != null) {
            TextureImage image = image(record);
            runInBackground(() -> {
                Files.write(target.toPath(), encode(image, target.getName()));
                return target;
            }, file -> setStatus(text("exported", file.getName())));
        }
    }

    private void exportSelected() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(text("export_all"));
        File folder = chooser.showDialog(getScene().getWindow());
        if (folder == null) {
            return;
        }
        List<MTDTableRecord> selected = selection();
        runInBackground(() -> {
            for (MTDTableRecord record : selected) {
                String name = withoutExtension(record.name()) + ".tga";
                Files.write(new File(folder, name).toPath(), encode(image(record), name));
            }
            return folder;
        }, file -> setStatus(text("exported", file.getName())));
    }

    private void copy() {
        List<MTDTableRecord> selected = selection();
        if (selected.size() != 1) {
            return;
        }
        TextureImage image = image(selected.getFirst());
        WritableImage copy = new WritableImage(image.width(), image.height());
        copy.getPixelWriter().setPixels(0, 0, image.width(), image.height(), PixelFormat.getIntArgbInstance(),
                image.pixels(), 0, image.width());
        ClipboardContent clipboard = new ClipboardContent();
        clipboard.putImage(copy);
        Clipboard.getSystemClipboard().setContent(clipboard);
        setStatus(text("copied", selected.getFirst().name()));
    }

    @Override
    protected void release() {
        searchDelay.stop();
        atlas = null;
        canvas.setImage(null);
    }
}
