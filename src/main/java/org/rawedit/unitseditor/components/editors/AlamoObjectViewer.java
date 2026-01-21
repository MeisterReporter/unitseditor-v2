package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Framebuffer;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ModelRenderer;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

public class AlamoObjectViewer extends StackPane implements Editor {

    public static final String NOTIFICATION_ID = "ALAMO_LOADING_%d";

    private static final Logger log = Logger.getClientInstance();

    // -------------
    // Components --
    // -------------

    private ImageView imageView;
    private WritableImage renderTarget;

    // -------------
    // Attributes --
    // -------------

    // File loading
    private File file;

    private Thread alamoLoadingThread;

    private final int progressUpdate = 500;
    private int progressCounter = 0;

    // Rendering
    private ModelRenderer renderer;
    private Framebuffer buffer;
    private AnimationTimer renderLoop;
    private CountDownLatch rendererSetup;

    private long lastFrameTime = 0;
    /**
     * Maximum time a frame should need to render for ~60 FPS, in nanoseconds.
     */
    private final long frameDelay = 16_666_667;

    private int width = 800;
    private int height = 600;

    // Mouse Input
    private double lastMouseX;
    private double lastMouseY;
    private boolean isDragging = false;

    public AlamoObjectViewer() {
        this.rendererSetup = new CountDownLatch(1);
        initUI();
        initGL();
    }

    private void initUI() {
        this.imageView = new ImageView();
        imageView.fitWidthProperty().bind(widthProperty());
        imageView.fitHeightProperty().bind(heightProperty());

        this.getChildren().add(this.imageView);

        setupMouseControls();

        widthProperty().addListener((obs, oldVal, newVal) -> handleResize());
        heightProperty().addListener((obs, oldVal, newVal) -> handleResize());

        sceneProperty().addListener((obs, old, newScene) -> {
            if (renderer != null && renderLoop != null) {
                if (newScene != null) {
                    renderLoop.start();
                } else {
                    renderLoop.stop();
                }
            }
        });
    }

    private void initGL() {
        try {
            // Create Context and reserve space
            width = (int) Math.max(getWidth(), 1);
            height = (int) Math.max(getHeight(), 1);
            this.renderTarget = new WritableImage(width, height);

            GLContext.getInstance().init();
            GLContext.getInstance().makeCurrent();

            if (this.renderer == null)
                this.renderer = new ModelRenderer();
            this.renderer.init(width, height);

            this.buffer = new Framebuffer(width, height);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        rendererSetup.countDown();
    }

    private void setupMouseControls() {
        // Drag to Rotate
        setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                isDragging = true;
                lastMouseX = event.getX();
                lastMouseY = event.getY();
            }
        });

        setOnMouseReleased(event -> {
            isDragging = false;
        });

        setOnMouseDragged(event -> {
            if (isDragging) {
                double deltaX = event.getX() - lastMouseX;
                double deltaY = event.getY() - lastMouseY;

                lastMouseX = event.getX();
                lastMouseY = event.getY();

                // Rotate Camera
                Camera camera = renderer.getCamera();
                camera.rotate((float) -deltaX * 0.5f, (float) -deltaY * 0.5f);
            }
        });

        // Scroll to Zoom
        addEventFilter(ScrollEvent.SCROLL, event -> {
            Camera camera = renderer.getCamera();
            // TODO: Make scroll speed configurable
            camera.zoom((float) event.getDeltaY() * 0.1f);
            event.consume();
        });
    }

    private void handleResize() {
        if (getWidth() > 0 && getHeight() > 0) {
            rendererSetup = new CountDownLatch(1);
            int newWidth = (int) getWidth();
            int newHeight = (int) getHeight();

            if (newWidth != width || newHeight != height) {
                width = newWidth;
                height = newHeight;

                Platform.runLater(() -> {
                    buffer.resize(width, height);
                    renderer.resize(width, height);
                    renderTarget = new WritableImage(width, height);
                    imageView.setImage(renderTarget);
                });
            }
            rendererSetup.countDown();
        }
    }

    private void startRenderLoop() {
        renderLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (now - lastFrameTime >= frameDelay) {
                    renderFrame();
                    lastFrameTime = now;
                }
            }
        };
        renderLoop.start();
    }

    private void renderFrame() {
        if (buffer == null || renderer == null) return;

        // OpenGL Rendering
        GLContext.getInstance().makeCurrent();

        buffer.bind();
        renderer.render();
        buffer.unbind();

        // Write from OpenGL to JavaFX
        ByteBuffer pixels = buffer.readPixels();

        Platform.runLater(() -> {
            if (renderTarget != null) {
                renderTarget.getPixelWriter().setPixels(
                        0, 0,
                        buffer.getWidth(),
                        buffer.getHeight(),
                        PixelFormat.getByteBgraInstance(), // BGRA for JavaFX
                        pixels,
                        buffer.getWidth() * 4
                );
            }
        });
    }

    // -------------------
    // Editor Functions --
    // -------------------

    @Override
    public void loadFile(File file) {
        this.file = file;
        final String id = NOTIFICATION_ID.formatted(file.getAbsolutePath().hashCode());
        ProgressNotificationManager manager = ProgressNotificationManager.getInstance();
        ProgressNotification notification = manager.createNotification(id,
                "Loading %s".formatted(file.getName()));
        notification.setIndeterminate(false);
        this.alamoLoadingThread = new Thread(() -> {
            AlamoParser parser = new AlamoParser();
            AlamoObjectFile alo = null;
            try {
                parser.setProgressListener((cur, max) -> {
                    if (progressCounter == 0) {
                        Platform.runLater(() -> {
                            notification.setProgress((double) cur / max);
                            notification.setMessage("%d / %d Bytes".formatted(cur, max));
                        });
                    }
                    progressCounter++;
                    progressCounter %= progressUpdate;
                });
                alo = parser.parse(new FileInputStream(this.file));
            } catch (FileNotFoundException e) {
                log.error(e);
            }
            Platform.runLater(() -> {
                notification.setCompleted(true);
                manager.removeNotification(id);
            });
            try {
                rendererSetup.await();
            } catch (InterruptedException e) {
                log.error(e);
            }
            AlamoObjectFile finalAlo = alo;
            Platform.runLater(() -> {
                if (renderer != null && finalAlo != null) {
                    GLContext.getInstance().makeCurrent();
                    renderer.loadModel(finalAlo);
                    startRenderLoop();
                } else {
                    // TODO: Add Error dialog
                    log.error("Renderer not initialized");
                }
            });
        });
        alamoLoadingThread.setDaemon(true);
        alamoLoadingThread.start();
    }

    @Override
    public void save() {
        // Read only Editor
    }

    @Override
    public void saveAs(File file) {
        // Read only Editor
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        // Read only format, no changes to listen to
        return false;
    }

    @Override
    public File getCurrentFile() {
        return file;
    }

    @Override
    public void dispose() {
        if (renderLoop != null) {
            renderLoop.stop();
        }

        if (renderer != null) {
            GLContext.getInstance().makeCurrent();
            renderer.cleanup();
        }

        if (buffer != null) {
            buffer.dispose();
        }
    }

    @Override
    public void gotoLineColumn(int line, int column) {
        // Binary format has no lines
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        // Read only format, no changes to listen to
    }
}
