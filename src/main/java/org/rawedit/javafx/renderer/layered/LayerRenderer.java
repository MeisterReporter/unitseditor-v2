package org.rawedit.javafx.renderer.layered;

import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Affine;

import java.util.ArrayList;
import java.util.List;

/**
 * High-performance 2D layer renderer with animation support. Renders multiple image layers with transformations at 60
 * FPS.
 * <p>
 * Features:
 * <ul>
 *     <li>Multiple layers with independent transformations</li>
 *     <li>Layer tiling/looping in X and Y directions</li>
 *     <li>Smooth property animations with configurable easing</li>
 *     <li>Frame-rate limiting to 60 FPS</li>
 *     <li>Efficient canvas-based rendering</li>
 * </ul>
 */
public class LayerRenderer {

    private static final double TARGET_FPS = 60.0;
    private static final double FRAME_TIME_NANOS = 1_000_000_000.0 / TARGET_FPS;

    private final Canvas canvas;
    private final GraphicsContext gc;
    private final List<RenderLayer> layers;
    private final AnimationTimer renderLoop;

    private Runnable onFrame;
    private long lastFrameTime = 0;
    private boolean running = false;

    private int width;
    private int height;

    /**
     * Creates a new LayerRenderer with specified dimensions.
     *
     * @param width  Canvas width in pixels
     * @param height Canvas height in pixels
     */
    public LayerRenderer(int width, int height) {
        this.width = width;
        this.height = height;
        this.layers = new ArrayList<>();

        this.canvas = new Canvas(width, height);
        this.gc = canvas.getGraphicsContext2D();

        this.renderLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastFrameTime == 0) {
                    lastFrameTime = now;
                    return;
                }

                double deltaTime = (now - lastFrameTime) / 1_000_000_000.0;

                // Limit to 60 FPS
                if ((now - lastFrameTime) >= FRAME_TIME_NANOS) {
                    update(deltaTime);
                    render();
                    lastFrameTime = now;
                    if (onFrame != null) onFrame.run();
                }
            }
        };
    }

    /**
     * Adds a render layer to the stack. Layers are rendered in the order they are added (painter's algorithm).
     *
     * @param layer The layer to add
     */
    public void addLayer(RenderLayer layer) {
        layers.add(layer);
    }

    /**
     * Removes a layer from the render stack.
     *
     * @param layer The layer to remove
     *
     * @return true if the layer was removed
     */
    public boolean removeLayer(RenderLayer layer) {
        return layers.remove(layer);
    }

    /**
     * Removes all layers from the renderer.
     */
    public void clearLayers() {
        layers.clear();
    }

    /**
     * Returns all active layers.
     *
     * @return Unmodifiable view of the layer list
     */
    public List<RenderLayer> getLayers() {
        return new ArrayList<>(layers);
    }

    /**
     * Starts the rendering loop.
     */
    public void start() {
        if (!running) {
            running = true;
            lastFrameTime = 0;
            renderLoop.start();
        }
    }

    /**
     * Stops the rendering loop.
     */
    public void stop() {
        if (running) {
            running = false;
            renderLoop.stop();
        }
    }

    /**
     * Checks if the renderer is currently running.
     *
     * @return true if rendering loop is active
     */
    public boolean isRunning() {
        return running;
    }

    /**
     * Updates all layer animations.
     *
     * @param deltaTime Time elapsed since last frame in seconds
     */
    private void update(double deltaTime) {
        for (RenderLayer layer : layers) {
            if (layer.isVisible()) {
                layer.update(deltaTime);
            }
        }
    }

    /**
     * Renders all visible layers to the canvas.
     */
    private void render() {
        // Clear canvas
        gc.clearRect(0, 0, width, height);

        // Render layers in order
        for (RenderLayer layer : layers) {
            if (layer.isVisible() && layer.getImage() != null) {
                renderLayer(layer);
            }
        }
    }

    /**
     * Renders a single layer with its current transformation.
     *
     * @param layer The layer to render
     */
    private void renderLayer(RenderLayer layer) {
        gc.save();

        try {
            LayerTransform transform = layer.getTransform();
            Image image = layer.getImage();

            // Calculate scaled dimensions preserving aspect ratio
            ScaledDimensions scaled = calculateScaledDimensions(image);

            // Calculate pivot point in pixels
            double pivotPixelX = scaled.width * transform.pivotX;
            double pivotPixelY = scaled.height * transform.pivotY;

            // Apply transformation with pivot support
            Affine affine = new Affine();

            // Translate to position
            affine.appendTranslation(transform.x, transform.y);

            // Translate to pivot point
            affine.appendTranslation(pivotPixelX, pivotPixelY);

            // Apply rotation and scale around pivot
            affine.appendRotation(transform.rotation);
            affine.appendScale(transform.scaleX, transform.scaleY);

            // Translate back from pivot
            affine.appendTranslation(-pivotPixelX, -pivotPixelY);

            gc.setTransform(affine);
            gc.setGlobalAlpha(transform.alpha);

            if (layer.isLooping()) {
                renderTiledLayer(layer, image, scaled);
            } else {
                // Center the scaled image
                double offsetX = (width - scaled.width) / 2.0;
                double offsetY = (height - scaled.height) / 2.0;
                gc.drawImage(image, offsetX, offsetY, scaled.width, scaled.height);
            }

        } finally {
            gc.restore();
        }
    }

    /**
     * Renders a tiled/looping layer by repeating the image.
     *
     * @param layer  The layer to tile
     * @param image  The image to repeat
     * @param scaled The scaled dimensions preserving aspect ratio
     */
    private void renderTiledLayer(RenderLayer layer, Image image, ScaledDimensions scaled) {
        LayerTransform transform = layer.getTransform();
        double imgWidth = scaled.width * transform.scaleX;
        double imgHeight = scaled.height * transform.scaleY;

        // Calculate how many tiles we need to cover the canvas
        int tilesX = (int) Math.ceil(width / imgWidth) + 2;
        int tilesY = (int) Math.ceil(height / imgHeight) + 2;

        // Calculate offset for seamless looping
        double offsetX = (transform.x % imgWidth) - imgWidth;
        double offsetY = (transform.y % imgHeight) - imgHeight;

        // Reset transform for tiling
        gc.setTransform(new Affine());

        for (int y = 0; y < tilesY; y++) {
            for (int x = 0; x < tilesX; x++) {
                double drawX = offsetX + (x * imgWidth);
                double drawY = offsetY + (y * imgHeight);
                gc.drawImage(image, drawX, drawY, imgWidth, imgHeight);
            }
        }
    }

    /**
     * Calculates scaled dimensions for an image that fit within the renderer bounds while preserving the original
     * aspect ratio.
     *
     * @param image The image to scale
     *
     * @return Scaled dimensions that fit within renderer bounds
     */
    private ScaledDimensions calculateScaledDimensions(Image image) {
        if (image == null) {
            return new ScaledDimensions(width, height);
        }

        double imgWidth = image.getWidth();
        double imgHeight = image.getHeight();

        if (imgWidth == 0 || imgHeight == 0) {
            return new ScaledDimensions(width, height);
        }

        double imgAspect = imgWidth / imgHeight;
        double canvasAspect = (double) width / height;

        double scaledWidth;
        double scaledHeight;

        if (imgAspect > canvasAspect) {
            // Image is wider than canvas - fit to width
            scaledWidth = width;
            scaledHeight = width / imgAspect;
        } else {
            // Image is taller than canvas - fit to height
            scaledHeight = height;
            scaledWidth = height * imgAspect;
        }

        return new ScaledDimensions(scaledWidth, scaledHeight);
    }

    /**
     * Helper class to store scaled dimensions.
     */
    private static class ScaledDimensions {
        final double width;
        final double height;

        ScaledDimensions(double width, double height) {
            this.width = width;
            this.height = height;
        }
    }

    /**
     * Captures the current rendered frame as an Image.
     *
     * @return Snapshot of the current canvas state
     */
    public Image snapshot() {
        WritableImage snapshot = new WritableImage(width, height);
        canvas.snapshot(null, snapshot);
        return snapshot;
    }

    /**
     * Returns the underlying canvas for display purposes.
     *
     * @return The render canvas
     */
    public Canvas getCanvas() {
        return canvas;
    }

    /**
     * Resizes the canvas and updates all layer boundaries.
     *
     * @param width  New width in pixels
     * @param height New height in pixels
     */
    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
        canvas.setWidth(width);
        canvas.setHeight(height);
    }

    /**
     * Returns the current canvas width.
     *
     * @return Width in pixels
     */
    public int getWidth() {
        return width;
    }

    /**
     * Returns the current canvas height.
     *
     * @return Height in pixels
     */
    public int getHeight() {
        return height;
    }

    public void setOnFrameCallback(Runnable onFrame) {
        this.onFrame = onFrame;
    }
}
