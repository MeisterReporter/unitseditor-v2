package org.rawedit.unitseditor.components.editors;

import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.rawedit.unitseditor.components.editors.common.AssetEditor;
import org.rawedit.unitseditor.components.editors.common.EditorUi;
import org.rawedit.unitseditor.components.editors.common.ImageCanvas;
import org.rawedit.unitseditor.petroglyph.files.texture.ImageScaler;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureContainer;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile.WriteOptions;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFormat;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

/**
 * Editor for textures: {@code .dds}, {@code .tga}, {@code .png}, {@code .jpg} and {@code .bmp}.
 * <p>
 * Every edit starts from the uncompressed image, so several edits of a DXT texture do not add up their losses. The view
 * always shows what the file will contain, including the artifacts of the compression.
 */
public class TextureEditor extends AssetEditor<TextureEditor.State> {

    /**
     * A version of the texture.
     *
     * @param source  the uncompressed image all edits are based on
     * @param options how the file is written
     * @param encoded the content of the file
     * @param texture the decoded content
     */
    protected record State(TextureImage source, WriteOptions options, byte[] encoded, TextureFile texture) {

        long memory() {
            return encoded.length + 4L * source.width() * source.height() * 2;
        }
    }

    private final ImageCanvas canvas = new ImageCanvas();
    private final Label zoomLabel = new Label();
    private final Label pixelLabel = new Label();
    private final ToggleGroup channelGroup = new ToggleGroup();

    private final ComboBox<Integer> mipSelection = new ComboBox<>();
    private final ComboBox<Integer> surfaceSelection = new ComboBox<>();
    private final HBox levelBox = new HBox(6);

    private final Label formatValue;
    private final Label sizeValue;
    private final Label mipValue;
    private final Label fileSizeValue;
    private final Label sizeHint = EditorUi.hint("");
    private final Label typeHint = EditorUi.hint("");

    private final VBox formatSection;
    private final ComboBox<TextureFormat> formatSelection = new ComboBox<>();
    private final CheckBox mipCheck = new CheckBox();
    private final VBox transformSection;
    private final Button powerOfTwoButton;

    private State state;
    private boolean updating = false;

    public TextureEditor() {
        super("asset_editors", true);
        content.getChildren().add(canvas);

        // Toolbar: zoom, channels, levels
        zoomLabel.setMinWidth(46);
        zoomLabel.setAlignment(Pos.CENTER);
        zoomLabel.getStyleClass().add("small");
        canvas.zoomProperty().addListener((obs, old, zoom) -> updateZoomLabel());
        toolbar.getChildren().addAll(
                EditorUi.iconButton("editor/zoom_out", text("common.zoom_out"), () -> canvas.zoomBy(0.8)),
                zoomLabel,
                EditorUi.iconButton("editor/zoom_in", text("common.zoom_in"), () -> canvas.zoomBy(1.25)),
                EditorUi.textButton("1:1", text("common.zoom_original"), () -> canvas.setZoom(1)),
                EditorUi.iconButton("editor/fit", text("common.zoom_fit"), canvas::fit),
                EditorUi.separator()
        );
        addChannel("RGBA", ImageCanvas.Channels.RGBA, "texture.channel.rgba");
        addChannel("RGB", ImageCanvas.Channels.RGB, "texture.channel.rgb");
        addChannel("R", ImageCanvas.Channels.RED, "texture.channel.r");
        addChannel("G", ImageCanvas.Channels.GREEN, "texture.channel.g");
        addChannel("B", ImageCanvas.Channels.BLUE, "texture.channel.b");
        addChannel("A", ImageCanvas.Channels.ALPHA, "texture.channel.a");
        channelGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (selected == null) {
                old.setSelected(true);
            } else {
                canvas.setChannels((ImageCanvas.Channels) selected.getUserData());
            }
        });
        levelBox.setAlignment(Pos.CENTER_LEFT);
        levelBox.getChildren().addAll(EditorUi.separator(), surfaceSelection, mipSelection);
        surfaceSelection.setConverter(converter(index -> text(
                state.texture().cube() ? "texture.face" : "texture.slice", index + 1)));
        mipSelection.setConverter(converter(index -> {
            TextureImage level = state.texture().surfaces().getFirst().get(index);
            return text("texture.level", index, level.width(), level.height());
        }));
        surfaceSelection.valueProperty().addListener((obs, old, value) -> showLevel());
        mipSelection.valueProperty().addListener((obs, old, value) -> showLevel());
        toolbar.getChildren().add(levelBox);

        // Information
        GridPane info = EditorUi.fields();
        formatValue = EditorUi.addValue(info, text("texture.format"));
        sizeValue = EditorUi.addValue(info, text("texture.size"));
        mipValue = EditorUi.addValue(info, text("texture.mips"));
        fileSizeValue = EditorUi.addValue(info, text("common.file_size"));
        sizeHint.getStyleClass().add("warning");
        sidePanel.getChildren().add(EditorUi.section(text("common.info"), info, typeHint, sizeHint));

        // Format of the file
        formatSelection.setConverter(new StringConverter<>() {
            @Override
            public String toString(TextureFormat format) {
                return format == null ? "" : text("texture.format." + format.name().toLowerCase());
            }

            @Override
            public TextureFormat fromString(String string) {
                return null;
            }
        });
        formatSelection.setMaxWidth(Double.MAX_VALUE);
        formatSelection.valueProperty().addListener((obs, old, format) -> {
            if (!updating && format != null) {
                apply(state.source(), state.options().withFormat(format));
            }
        });
        mipCheck.setText(text("texture.mip_maps"));
        mipCheck.selectedProperty().addListener((obs, old, selected) -> {
            if (!updating) {
                apply(state.source(), state.options().withMipMaps(selected));
            }
        });
        formatSection = EditorUi.section(text("texture.storage"), formatSelection, mipCheck,
                EditorUi.hint(text("texture.storage.hint")));
        sidePanel.getChildren().add(formatSection);

        // Edits
        Button flipHorizontal = EditorUi.iconButton("editor/flip", text("texture.flip_horizontal"),
                () -> transform(TextureImage::flipHorizontally));
        Button flipVertical = EditorUi.iconButton("editor/flip", text("texture.flip_vertical"),
                () -> transform(TextureImage::flipVertically));
        flipVertical.getGraphic().setRotate(90);
        Button rotateLeft = EditorUi.iconButton("editor/rotate_right", text("texture.rotate_left"),
                () -> transform(image -> image.rotate(false)));
        rotateLeft.getGraphic().setScaleX(-1);
        Button rotateRight = EditorUi.iconButton("editor/rotate_right", text("texture.rotate_right"),
                () -> transform(image -> image.rotate(true)));
        powerOfTwoButton = EditorUi.actionButton("editor/fit", "", this::resizeToPowerOfTwo);
        transformSection = EditorUi.section(text("texture.transform"),
                new HBox(4, flipHorizontal, flipVertical, rotateLeft, rotateRight), powerOfTwoButton);
        sidePanel.getChildren().add(transformSection);

        Button replace = EditorUi.actionButton("editor/import", text("common.replace"), this::replace);
        replace.disableProperty().bind(busyProperty());
        VBox files = EditorUi.section(text("common.file"), replace,
                EditorUi.actionButton("editor/export", text("common.export"), this::export),
                EditorUi.actionButton("content_copy", text("common.copy_image"), this::copy));
        files.getStyleClass().add("last");
        sidePanel.getChildren().add(files);
        formatSection.disableProperty().bind(busyProperty());
        transformSection.disableProperty().bind(busyProperty());

        pixelLabel.getStyleClass().add("small");
        canvas.addEventHandler(MouseEvent.MOUSE_MOVED, event -> showPixel(event.getX(), event.getY()));
        canvas.addEventHandler(MouseEvent.MOUSE_EXITED, event -> pixelLabel.setText(""));
        finishLayout();
    }

    private void addChannel(String name, ImageCanvas.Channels channels, String tooltip) {
        ToggleButton button = EditorUi.textToggle(name, text(tooltip));
        button.getStyleClass().add("channel-button");
        button.setUserData(channels);
        button.setToggleGroup(channelGroup);
        button.setSelected(channels == ImageCanvas.Channels.RGBA);
        toolbar.getChildren().add(button);
    }

    private static StringConverter<Integer> converter(IntFunction<String> toString) {
        return new StringConverter<>() {
            @Override
            public String toString(Integer value) {
                return value == null ? "" : toString.apply(value);
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        };
    }

    // ----------
    // Content --
    // ----------

    @Override
    protected State read(byte[] data, String fileName) throws IOException {
        TextureFile texture = TextureFile.read(data);
        return new State(texture.image(), WriteOptions.of(texture), data, texture);
    }

    @Override
    protected void show(State state) {
        this.state = state;
        TextureFile texture = state.texture();
        updating = true;
        TextureContainer container = texture.container();
        boolean dds = container == TextureContainer.DDS;
        formatValue.setText(container.name() + ", " + texture.formatName());
        sizeValue.setText("%d × %d".formatted(texture.width(), texture.height()));
        mipValue.setText(dds ? String.valueOf(texture.mipCount()) : text("texture.mips.none"));
        fileSizeValue.setText(EditorUi.formatSize(state.encoded().length));

        TextureContainer byName = getCurrentFile() == null ? null : TextureContainer.byName(getCurrentFile().getName());
        typeHint.setText(byName != null && byName != container
                ? text("texture.other_type", container.name(), byName.extension()) : "");
        EditorUi.setShown(typeHint, !typeHint.getText().isEmpty());
        boolean powerOfTwo = texture.image().isPowerOfTwo();
        sizeHint.setText(powerOfTwo ? "" : text("texture.not_power_of_two"));
        EditorUi.setShown(sizeHint, !powerOfTwo);

        // Only the edits that are possible
        EditorUi.setShown(formatSection, texture.isEditable() && container.supportsAlpha());
        EditorUi.setShown(transformSection, texture.isEditable());
        EditorUi.setShown(mipCheck, dds);
        formatSelection.getItems().setAll(dds
                ? List.of(TextureFormat.DXT1, TextureFormat.DXT3, TextureFormat.DXT5, TextureFormat.ARGB8,
                TextureFormat.RGB8) : List.of(TextureFormat.ARGB8, TextureFormat.RGB8));
        formatSelection.setValue(state.options().format());
        mipCheck.setSelected(state.options().mipMaps());
        EditorUi.setShown(powerOfTwoButton, !powerOfTwo);
        powerOfTwoButton.setText(text("texture.resize", ImageScaler.nearestPowerOfTwo(texture.width()),
                ImageScaler.nearestPowerOfTwo(texture.height())));

        int surfaces = texture.surfaces().size();
        fill(surfaceSelection, surfaces);
        fill(mipSelection, texture.mipCount());
        EditorUi.setShown(surfaceSelection, surfaces > 1);
        EditorUi.setShown(mipSelection, texture.mipCount() > 1);
        EditorUi.setShown(levelBox, surfaces > 1 || texture.mipCount() > 1);
        updating = false;
        showLevel();
        updateZoomLabel();
    }

    private static void fill(ComboBox<Integer> selection, int count) {
        Integer selected = selection.getValue();
        // Clearing first makes the converter read the texts again
        selection.getItems().clear();
        for (int i = 0; i < count; i++) {
            selection.getItems().add(i);
        }
        selection.setValue(selected != null && selected < count ? selected : 0);
    }

    private void showLevel() {
        if (updating || surfaceSelection.getValue() == null || mipSelection.getValue() == null) {
            return;
        }
        List<TextureImage> levels = state.texture().surfaces().get(surfaceSelection.getValue());
        canvas.setImage(levels.get(Math.min(mipSelection.getValue(), levels.size() - 1)));
    }

    private void updateZoomLabel() {
        double percent = canvas.zoomProperty().get() * 100;
        zoomLabel.setText(percent < 10 ? "%.1f %%".formatted(percent) : "%.0f %%".formatted(percent));
    }

    private void showPixel(double x, double y) {
        TextureImage image = canvas.getImage();
        if (image == null) {
            return;
        }
        Point2D position = canvas.toImage(x, y);
        int column = (int) Math.floor(position.getX());
        int row = (int) Math.floor(position.getY());
        if (column < 0 || row < 0 || column >= image.width() || row >= image.height()) {
            pixelLabel.setText("");
            return;
        }
        int pixel = image.pixels()[row * image.width() + column];
        pixelLabel.setText("X %d  Y %d   R %d  G %d  B %d  A %d".formatted(column, row, pixel >> 16 & 0xFF,
                pixel >> 8 & 0xFF, pixel & 0xFF, pixel >>> 24));
    }

    @Override
    protected byte[] write() {
        return state.encoded();
    }

    // --------
    // Edits --
    // --------

    /**
     * Encodes the image in the background and makes the result the new version.
     */
    private void apply(TextureImage image, WriteOptions options) {
        State before = state;
        runInBackground(() -> {
            byte[] encoded = TextureFile.write(image, options);
            return new State(image, options, encoded, TextureFile.read(encoded));
        }, after -> {
            show(after);
            pushEdit(new Edit() {
                @Override
                public void undo() {
                    show(before);
                }

                @Override
                public void redo() {
                    show(after);
                }

                @Override
                public long memory() {
                    return before.memory();
                }
            });
        });
    }

    private void transform(UnaryOperator<TextureImage> operation) {
        apply(operation.apply(state.source()), state.options());
    }

    private void resizeToPowerOfTwo() {
        TextureImage source = state.source();
        apply(ImageScaler.resize(source, ImageScaler.nearestPowerOfTwo(source.width()),
                ImageScaler.nearestPowerOfTwo(source.height())), state.options());
    }

    private void replace() {
        File file = chooseOpenFile(text("common.replace"), 
                filter(text("texture.files"), "dds", "tga", "png", "jpg", "jpeg", "bmp"));
        if (file != null) {
            replace(file);
        }
    }

    /**
     * Replaces the image by that of another file. Type and format of the current file are kept, but an image with
     * transparency gets a format that can store it.
     */
    public void replace(File file) {
        runInBackground(() -> TextureFile.read(Files.readAllBytes(file.toPath())).image(), image -> {
            WriteOptions options = state.texture().isEditable() ? state.options()
                    : new WriteOptions(TextureContainer.DDS, TextureFormat.DXT5, true);
            if (options.container() == TextureContainer.DDS && !options.format().hasAlpha() && image.isTranslucent()) {
                options = options.withFormat(TextureFormat.DXT5);
            }
            apply(image, options);
        });
    }

    private void export() {
        File target = chooseSaveFile(text("common.export"), baseName(), "png",
                filter("PNG", "png"), filter("TGA", "tga"), filter("DDS", "dds"), filter("JPG", "jpg"),
                filter("BMP", "bmp"));
        if (target != null) {
            export(target);
        }
    }

    /**
     * Writes the shown level as another file; the type depends on the extension. DDS files get the current format.
     */
    public void export(File target) {
        TextureImage image = canvas.getImage();
        TextureContainer container = TextureContainer.byName(target.getName());
        TextureContainer type = container == null ? TextureContainer.PNG : container;
        TextureFormat format = state.options().format();
        if (type != TextureContainer.DDS) {
            format = image.isTranslucent() ? TextureFormat.ARGB8 : TextureFormat.RGB8;
        } else if (state.texture().container() != TextureContainer.DDS) {
            format = image.isTranslucent() ? TextureFormat.DXT5 : TextureFormat.DXT1;
        }
        WriteOptions options = new WriteOptions(type, format, type == TextureContainer.DDS);
        runInBackground(() -> {
            Files.write(target.toPath(), TextureFile.write(image, options));
            return target;
        }, file -> setStatus(text("common.exported", file.getName())));
    }

    private void copy() {
        TextureImage image = canvas.getImage();
        WritableImage copy = new WritableImage(image.width(), image.height());
        copy.getPixelWriter().setPixels(0, 0, image.width(), image.height(), PixelFormat.getIntArgbInstance(),
                image.pixels(), 0, image.width());
        ClipboardContent clipboard = new ClipboardContent();
        clipboard.putImage(copy);
        Clipboard.getSystemClipboard().setContent(clipboard);
        setStatus(text("common.copied"));
    }

    // ---------
    // Editor --
    // ---------

    @Override
    public Node[] bottomBarItems() {
        Region gap = new Region();
        gap.setMinWidth(16);
        return new Node[]{pixelLabel, gap, super.bottomBarItems()[0]};
    }
}
