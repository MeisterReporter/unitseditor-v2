package org.rawedit.unitseditor.components.editors.alamo;

import javafx.animation.AnimationTimer;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.AlamoRenderer;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Framebuffer;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;

import java.nio.ByteBuffer;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import static org.lwjgl.opengl.GL11.*;

/**
 * The 3D view of the Alamo editors with a slim toolbar on top.
 * <p>
 * OpenGL is started when the view is shown for the first time. If that fails, the view says so and the rest of the
 * editor stays usable. Nothing is drawn while the view is not visible, e.g. because another tab is open.
 */
public class AlamoViewport extends BorderPane {

    private static final Logger log = Logger.getClientInstance();

    private static final float FIELD_OF_VIEW = 45.0f;
    private static final float START_YAW = 35.0f;
    private static final float START_PITCH = 20.0f;
    private static final float MAX_DISTANCE = 9000.0f;

    /**
     * Shortest time between two frames in nanoseconds, a bit less than 1/60 s.
     */
    private static final long MIN_FRAME_TIME = 15_000_000;
    /**
     * Longest step in seconds. The time does not jump after the view was hidden or something else was busy.
     */
    private static final double MAX_STEP = 0.1;

    /**
     * The view gives up after this many frames in a row could not be drawn.
     */
    private static final int MAX_FAILED_FRAMES = 10;

    private static final float[] BACKGROUNDS = {0.1f, 0.3f, 0.6f, 0.0f};

    private final ToolBar toolBar = new ToolBar();
    private final StackPane container = new StackPane();
    private final ImageView imageView = new ImageView();
    private final Label message = new Label();
    private final ResourceBundle bundle;

    private AlamoRenderer renderer;
    private Framebuffer buffer;
    private OverlayRenderer overlay;
    private WritableImage image;
    private boolean failed;
    private int failedFrames = 0;
    private boolean disposed;

    private final AnimationTimer renderLoop;
    private long lastFrame = 0;

    // Camera
    private final Vector3f target = new Vector3f();
    private float distance = 250;
    private float yaw = START_YAW;
    private float pitch = START_PITCH;
    private final Vector3f homeTarget = new Vector3f();
    private float homeDistance = 250;
    private double lastMouseX;
    private double lastMouseY;

    // View options
    private boolean wireframe = false;
    private boolean grid = true;
    private int background = 0;

    private Consumer<AlamoRenderer> onReady = ready -> {
    };
    private DoubleConsumer onFrame = seconds -> {
    };
    private Consumer<LineBatch> linePainter = batch -> {
    };

    public AlamoViewport(ResourceBundle bundle) {
        this.bundle = bundle;
        message.getStyleClass().add("muted");
        message.setWrapText(true);
        message.setMouseTransparent(true);

        container.setMinSize(0, 0);
        container.getChildren().addAll(imageView, message);
        // The picture must not keep the container from getting smaller
        imageView.setManaged(false);
        setCenter(container);
        setMinSize(0, 0);

        toolBar.setStyle("-fx-padding: 4 8 4 8;");
        toolBar.getItems().addAll(
                EditorButtons.button("center_focus", bundle.getString("view.reset_camera"), this::resetCamera),
                EditorButtons.toggle("wireframe", bundle.getString("view.wireframe"), false,
                        value -> wireframe = value),
                EditorButtons.toggle("grid_on", bundle.getString("view.grid"), true, value -> grid = value),
                EditorButtons.button("contrast", bundle.getString("view.background"),
                        () -> background = (background + 1) % BACKGROUNDS.length)
        );
        setTop(toolBar);
        setupMouse();

        renderLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                tick(now);
            }
        };
        sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null && !disposed) {
                renderLoop.start();
            } else {
                renderLoop.stop();
            }
        });
    }

    // ----------
    // Set up  --
    // ----------

    /**
     * Adds buttons behind those every view has.
     */
    public void addTools(Node... tools) {
        toolBar.getItems().add(new Separator(Orientation.VERTICAL));
        toolBar.getItems().addAll(tools);
    }

    /**
     * Adds a button that shows or hides the bones.
     */
    public ToggleButton addToggle(String icon, String tooltip, boolean selected, Consumer<Boolean> action) {
        ToggleButton button = EditorButtons.toggle(icon, tooltip, selected, action);
        toolBar.getItems().add(4, button);
        return button;
    }

    /**
     * @param onReady runs once OpenGL can be used, and again never
     */
    public void setOnReady(Consumer<AlamoRenderer> onReady) {
        this.onReady = onReady;
        if (renderer != null) {
            GLContext.getInstance().makeCurrent();
            onReady.accept(renderer);
        }
    }

    /**
     * @param onFrame runs before every frame with the seconds since the last one. OpenGL can be used there.
     */
    public void setOnFrame(DoubleConsumer onFrame) {
        this.onFrame = onFrame;
    }

    /**
     * @param linePainter adds the lines that are drawn over the model
     */
    void setLinePainter(Consumer<LineBatch> linePainter) {
        this.linePainter = linePainter;
    }

    /**
     * Shows a text in the middle of the view, null removes it.
     */
    public void showMessage(String text) {
        message.setText(text == null ? "" : text);
    }

    /**
     * The renderer, or null if OpenGL was not started yet. {@link GLContext#makeCurrent()} was called for it.
     */
    public AlamoRenderer getRenderer() {
        if (renderer != null) GLContext.getInstance().makeCurrent();
        return renderer;
    }

    private boolean startOpenGL() {
        try {
            GLContext.getInstance().init();
            GLContext.getInstance().makeCurrent();
            AlamoRenderer started = new AlamoRenderer();
            started.init(1, 1);
            buffer = new Framebuffer(1, 1);
            overlay = new OverlayRenderer();
            renderer = started;
            onReady.accept(renderer);
            return true;
        } catch (Exception | LinkageError e) {
            fail(e);
            return false;
        }
    }

    private void fail(Throwable reason) {
        log.error("3D view: " + reason);
        if (reason instanceof Exception exception) log.error(exception);
        failed = true;
        renderLoop.stop();
        imageView.setImage(null);
        showMessage(bundle.getString("view.failed").formatted(reason.getMessage()));
    }

    // ------------
    // Rendering --
    // ------------

    private void tick(long now) {
        if (failed || disposed || !isShown()) {
            lastFrame = 0;
            return;
        }
        if (now - lastFrame < MIN_FRAME_TIME) return;
        if (renderer == null && !startOpenGL()) return;
        double seconds = lastFrame == 0 ? 0 : Math.min((now - lastFrame) / 1E9, MAX_STEP);
        lastFrame = now;
        try {
            renderFrame(seconds);
            failedFrames = 0;
        } catch (Exception e) {
            // A texture or shader that cannot be loaded must not end the view, the user may be about to change it
            if (++failedFrames >= MAX_FAILED_FRAMES) {
                fail(e);
                return;
            }
            log.error(e);
            showMessage(bundle.getString("view.problem").formatted(e.getMessage()));
        }
    }

    /**
     * A tab that is not selected stays in the scene, but one of its parents is not visible.
     */
    private boolean isShown() {
        if (container.getWidth() < 1 || container.getHeight() < 1) return false;
        for (Node node = this; node != null; node = node.getParent()) {
            if (!node.isVisible()) return false;
        }
        Window window = getScene() != null ? getScene().getWindow() : null;
        return window != null && window.isShowing();
    }

    private void renderFrame(double seconds) {
        GLContext.getInstance().makeCurrent();
        double scale = getScene().getWindow().getOutputScaleX();
        int width = Math.max(1, (int) Math.round(container.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(container.getHeight() * scale));
        if (image == null || image.getWidth() != width || image.getHeight() != height) {
            buffer.resize(width, height);
            renderer.resize(width, height);
            image = new WritableImage(width, height);
            imageView.setImage(image);
        }
        imageView.setFitWidth(container.getWidth());
        imageView.setFitHeight(container.getHeight());

        onFrame.accept(seconds);
        renderer.update(seconds);
        renderer.getCamera().set(target, distance, yaw, pitch);

        buffer.bind();
        float gray = BACKGROUNDS[background];
        glClearColor(gray, gray, gray, 1);
        renderer.setWireframe(wireframe);
        renderer.render();

        Matrix4f matrix = renderer.getCamera().getProjection(width, height, false)
                .mul(renderer.getCamera().getViewMatrix());
        if (grid) overlay.drawGrid(matrix, distance);
        LineBatch lines = new LineBatch();
        linePainter.accept(lines);
        overlay.draw(matrix, lines.toArray(), false);

        buffer.unbind();

        ByteBuffer pixels = buffer.readPixels();
        image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getByteBgraPreInstance(), pixels,
                width * 4);
    }

    // ---------
    // Camera --
    // ---------

    private void setupMouse() {
        container.setOnMousePressed(event -> {
            lastMouseX = event.getX();
            lastMouseY = event.getY();
            container.requestFocus();
        });
        container.setOnMouseDragged(event -> {
            float deltaX = (float) (event.getX() - lastMouseX);
            float deltaY = (float) (event.getY() - lastMouseY);
            lastMouseX = event.getX();
            lastMouseY = event.getY();
            if (event.getButton() == MouseButton.PRIMARY && !event.isShiftDown()) {
                yaw -= deltaX * 0.5f;
                pitch = Math.clamp(pitch + deltaY * 0.5f, -89.0f, 89.0f);
            } else {
                pan(deltaX, deltaY);
            }
        });
        container.setOnScroll(event -> {
            // In steps of the distance, so that it works for a trooper as well as for a planet
            double factor = Math.pow(0.9, event.getDeltaY() / 40.0);
            distance = Math.clamp((float) (distance * factor), 0.5f, MAX_DISTANCE);
            event.consume();
        });
    }

    /**
     * Moves the camera sideways, so that the point under the mouse stays there.
     */
    private void pan(float deltaX, float deltaY) {
        if (renderer == null) return;
        Matrix4f view = renderer.getCamera().getViewMatrix();
        float unitsPerPixel = (float) (2 * distance * Math.tan(Math.toRadians(FIELD_OF_VIEW / 2))
                / Math.max(1, container.getHeight()));
        target.sub(new Vector3f(view.m00(), view.m10(), view.m20()).mul(deltaX * unitsPerPixel));
        target.add(new Vector3f(view.m01(), view.m11(), view.m21()).mul(deltaY * unitsPerPixel));
    }

    /**
     * Sets the place {@link #resetCamera()} goes to and goes there.
     *
     * @param center what to look at, in the space of the file
     * @param radius how much around it has to be visible
     */
    public void frame(Vector3f center, float radius) {
        homeTarget.set(RenderSpace.toRenderer(center));
        homeDistance = Math.clamp((float) (radius / Math.sin(Math.toRadians(FIELD_OF_VIEW / 2))), 1, MAX_DISTANCE);
        resetCamera();
    }

    public void resetCamera() {
        target.set(homeTarget);
        distance = homeDistance;
        yaw = START_YAW;
        pitch = START_PITCH;
    }

    // ----------
    // Cleanup --
    // ----------

    /**
     * Frees everything OpenGL holds for this view.
     */
    public void dispose() {
        if (disposed) return;
        disposed = true;
        renderLoop.stop();
        if (renderer != null) {
            GLContext.getInstance().makeCurrent();
            overlay.dispose();
            renderer.cleanup();
            buffer.dispose();
            renderer = null;
        }
        imageView.setImage(null);
        image = null;
    }
}
