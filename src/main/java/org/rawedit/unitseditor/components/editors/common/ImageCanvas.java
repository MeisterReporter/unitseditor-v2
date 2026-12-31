package org.rawedit.unitseditor.components.editors.common;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;

import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * Shows an image with zoom and pan on a checkerboard, as a whole or a single channel.
 * <p>
 * Only the visible part is drawn into a buffer of the size of the control, so images of any size (the largest texture
 * atlases have 8192x8192 pixels) stay fast and use no memory of the graphics card. Zoom with the mouse wheel, pan with
 * the middle or right mouse button; the left button pans too unless a click handler takes the event.
 */
public class ImageCanvas extends Region {

    /**
     * What is shown of the pixels.
     */
    public enum Channels {
        /** Colours with transparency. */
        RGBA,
        /** Colours without transparency. */
        RGB,
        RED, GREEN, BLUE, ALPHA
    }

    private static final double MINIMUM_ZOOM = 1 / 64.0;
    private static final double MAXIMUM_ZOOM = 64;
    private static final int CHECKER_SIZE = 8;
    private static final int BACKGROUND = 0xFF1E1F22;

    private final ImageView view = new ImageView();
    private final Canvas overlay = new Canvas();
    private PixelBuffer<IntBuffer> buffer;

    private TextureImage image;
    private Channels channels = Channels.RGBA;
    private Consumer<GraphicsContext> overlayPainter;

    private final DoubleProperty zoom = new SimpleDoubleProperty(1);
    /** Position of the image's upper left corner in the control. */
    private double offsetX;
    private double offsetY;
    /** Keep the whole image visible while the control changes its size. */
    private boolean fitting = true;

    /** An area to show as soon as the size of the control is known: x, y, width, height. */
    private double[] pendingReveal;

    private double dragX;
    private double dragY;
    private boolean dragging = false;

    public ImageCanvas() {
        getStyleClass().add("image-canvas");
        view.setMouseTransparent(true);
        overlay.setMouseTransparent(true);
        getChildren().addAll(view, overlay);
        setMinSize(0, 0);
        addEventHandler(ScrollEvent.SCROLL, event -> {
            if (event.getDeltaY() != 0) {
                zoomAt(event.getX(), event.getY(), Math.pow(1.25, Math.signum(event.getDeltaY())));
                event.consume();
            }
        });
        addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.isConsumed()) return;
            dragging = true;
            dragX = event.getX();
            dragY = event.getY();
            requestFocus();
        });
        addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (!dragging) return;
            fitting = false;
            offsetX += event.getX() - dragX;
            offsetY += event.getY() - dragY;
            dragX = event.getX();
            dragY = event.getY();
            setCursor(Cursor.CLOSED_HAND);
            repaint();
        });
        addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
            dragging = false;
            setCursor(Cursor.DEFAULT);
        });
        addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.MIDDLE && event.isStillSincePress()) {
                fit();
            }
        });
    }

    /**
     * Shows another image. Zoom and position are kept if it has the same size.
     */
    public void setImage(TextureImage image) {
        boolean sameSize = this.image != null && image != null && this.image.width() == image.width()
                && this.image.height() == image.height();
        this.image = image;
        if (!sameSize) {
            fit();
        }
        repaint();
    }

    public TextureImage getImage() {
        return image;
    }

    public void setChannels(Channels channels) {
        this.channels = channels;
        repaint();
    }

    /**
     * Draws on top of the image, in the coordinates of the control; use {@link #toView} to convert positions.
     */
    public void setOverlayPainter(Consumer<GraphicsContext> painter) {
        overlayPainter = painter;
    }

    public void repaint() {
        requestLayout();
    }

    // ----------------
    // Zoom and pan  --
    // ----------------

    public ReadOnlyDoubleProperty zoomProperty() {
        return zoom;
    }

    /**
     * Shows the whole image, small ones enlarged up to four times.
     */
    public void fit() {
        fitting = true;
        repaint();
    }

    private void applyFit() {
        if (image == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        double margin = 24;
        double fitted = Math.min((getWidth() - margin) / image.width(), (getHeight() - margin) / image.height());
        if (fitted > 1) {
            fitted = Math.min(Math.floor(fitted), 4);
        }
        zoom.set(Math.max(MINIMUM_ZOOM, fitted));
        center();
    }

    private void center() {
        offsetX = Math.round((getWidth() - image.width() * zoom.get()) / 2);
        offsetY = Math.round((getHeight() - image.height() * zoom.get()) / 2);
    }

    public void setZoom(double value) {
        zoomAt(getWidth() / 2, getHeight() / 2, value / zoom.get());
    }

    /**
     * Zooms around the centre of the control.
     */
    public void zoomBy(double factor) {
        zoomAt(getWidth() / 2, getHeight() / 2, factor);
    }

    private void zoomAt(double x, double y, double factor) {
        if (image == null) {
            return;
        }
        double value = Math.max(MINIMUM_ZOOM, Math.min(MAXIMUM_ZOOM, zoom.get() * factor));
        // Do not jump over the original size
        if (zoom.get() < 1 && value > 1 || zoom.get() > 1 && value < 1 || Math.abs(value - 1) < 0.02) {
            value = 1;
        }
        double ratio = value / zoom.get();
        offsetX = x - (x - offsetX) * ratio;
        offsetY = y - (y - offsetY) * ratio;
        zoom.set(value);
        fitting = false;
        repaint();
    }

    /**
     * Moves the image so that an area of it is visible, and zooms out if it does not fit.
     */
    public void reveal(double x, double y, double width, double height) {
        if (image == null || getWidth() <= 0) {
            pendingReveal = new double[]{x, y, width, height};
            return;
        }
        Point2D from = toView(x, y);
        Point2D to = toView(x + width, y + height);
        boolean visible = from.getX() >= 0 && from.getY() >= 0 && to.getX() <= getWidth() && to.getY() <= getHeight();
        if (visible && (to.getX() - from.getX()) > 24) {
            return;
        }
        double fitted = Math.min(getWidth() / width, getHeight() / height) * 0.5;
        zoom.set(Math.max(MINIMUM_ZOOM, Math.min(2, Math.min(fitted, Math.max(zoom.get(), 1)))));
        offsetX = getWidth() / 2 - (x + width / 2) * zoom.get();
        offsetY = getHeight() / 2 - (y + height / 2) * zoom.get();
        fitting = false;
        repaint();
    }

    /**
     * Converts a position in the image to one in the control.
     */
    public Point2D toView(double x, double y) {
        return new Point2D(offsetX + x * zoom.get(), offsetY + y * zoom.get());
    }

    /**
     * Converts a position in the control to one in the image, which may be outside of it.
     */
    public Point2D toImage(double x, double y) {
        return new Point2D((x - offsetX) / zoom.get(), (y - offsetY) / zoom.get());
    }

    // -------------
    // Rendering  --
    // -------------

    @Override
    protected double computePrefWidth(double height) {
        return 400;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 300;
    }

    @Override
    protected void layoutChildren() {
        int width = (int) Math.ceil(getWidth());
        int height = (int) Math.ceil(getHeight());
        if (width <= 0 || height <= 0) {
            return;
        }
        if (fitting) {
            applyFit();
        }
        if (pendingReveal != null && image != null) {
            double[] area = pendingReveal;
            pendingReveal = null;
            reveal(area[0], area[1], area[2], area[3]);
        }
        if (buffer == null || buffer.getWidth() != width || buffer.getHeight() != height) {
            buffer = new PixelBuffer<>(width, height, IntBuffer.allocate(width * height),
                    PixelFormat.getIntArgbPreInstance());
            view.setImage(new WritableImage(buffer));
            overlay.setWidth(width);
            overlay.setHeight(height);
        }
        render(buffer.getBuffer().array(), width, height);
        buffer.updateBuffer(pixels -> null);
        GraphicsContext graphics = overlay.getGraphicsContext2D();
        graphics.clearRect(0, 0, width, height);
        if (overlayPainter != null && image != null) {
            overlayPainter.accept(graphics);
        }
    }

    private void render(int[] target, int width, int height) {
        TextureImage source = image;
        if (source == null) {
            Arrays.fill(target, BACKGROUND);
            return;
        }
        double scale = 1 / zoom.get();
        double left = offsetX;
        double top = offsetY;
        // When shrinking, average up to 4x4 samples per pixel
        int samples = scale <= 1 ? 1 : (int) Math.min(4, Math.ceil(scale));
        IntStream.range(0, height).parallel().forEach(y -> {
            for (int x = 0; x < width; x++) {
                double sourceX = (x - left) * scale;
                double sourceY = (y - top) * scale;
                if (sourceX < 0 || sourceY < 0 || sourceX >= source.width() || sourceY >= source.height()) {
                    target[y * width + x] = BACKGROUND;
                    continue;
                }
                int a = 0, r = 0, g = 0, b = 0;
                for (int i = 0; i < samples; i++) {
                    int row = Math.min((int) (sourceY + (i * scale) / samples), source.height() - 1) * source.width();
                    for (int k = 0; k < samples; k++) {
                        int pixel = source.pixels()[row
                                + Math.min((int) (sourceX + (k * scale) / samples), source.width() - 1)];
                        a += pixel >>> 24;
                        r += pixel >> 16 & 0xFF;
                        g += pixel >> 8 & 0xFF;
                        b += pixel & 0xFF;
                    }
                }
                int count = samples * samples;
                target[y * width + x] = compose(a / count, r / count, g / count, b / count, x, y);
            }
        });
    }

    private int compose(int a, int r, int g, int b, int x, int y) {
        return switch (channels) {
            case RGBA -> {
                int checker = ((x / CHECKER_SIZE + y / CHECKER_SIZE) & 1) == 0 ? 0x46 : 0x36;
                int background = checker * (255 - a);
                yield 0xFF000000 | (r * a + background) / 255 << 16 | (g * a + background) / 255 << 8
                        | (b * a + background) / 255;
            }
            case RGB -> 0xFF000000 | r << 16 | g << 8 | b;
            case RED -> 0xFF000000 | r * 0x010101;
            case GREEN -> 0xFF000000 | g * 0x010101;
            case BLUE -> 0xFF000000 | b * 0x010101;
            case ALPHA -> 0xFF000000 | a * 0x010101;
        };
    }
}
