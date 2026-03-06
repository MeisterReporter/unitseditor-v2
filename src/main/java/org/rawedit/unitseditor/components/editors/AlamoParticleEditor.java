package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Framebuffer;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.AlamoRenderer;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

public class AlamoParticleEditor extends StackPane implements Editor {

    private static final Logger log = Logger.getClientInstance();

    // ─────────────
    // Components ──
    // ─────────────

    private ResourceBundle bundle;

    @FXML
    private AnchorPane renderContainer;
    @FXML
    private ImageView imageView;
    private WritableImage renderTarget;

    // ─────────────
    // Attributes ──
    // ─────────────

    private File file;

    private ParticleFile particle;
    private Thread alamoLoadingThread;

    // Rendering
    private AlamoRenderer renderer;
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

    private boolean isResizing = false;

    // Mouse Input
    private double lastMouseX;
    private double lastMouseY;
    private boolean isDragging = false;

    public AlamoParticleEditor() {
        this.rendererSetup = new CountDownLatch(1);
        initUI();
        initGL();
    }

    private void initUI() {
        FXMLLoader loader = new FXMLLoader(
                getClass().getClassLoader().getResource("org/rawedit/unitseditor/components/particle_editor.fxml")
        );
        this.bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        loader.setResources(this.bundle);
        loader.setController(this);

        try {
            Pane root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            this.setMinWidth(100);
            this.setMinHeight(0);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load UnitEditor.fxml", e);
        }

        imageView.fitWidthProperty().bind(renderContainer.widthProperty());
        imageView.fitHeightProperty().bind(renderContainer.heightProperty());

        getChildren().add(imageView);
        setMinSize(0, 0);

        setupMouseControls();

        renderContainer.widthProperty().addListener((obs, oldVal, newVal) -> handleResize());
        renderContainer.heightProperty().addListener((obs, oldVal, newVal) -> handleResize());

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
                this.renderer = new AlamoRenderer();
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
        if (renderContainer.getWidth() > 0 && renderContainer.getHeight() > 0) {
            isResizing = true;
            rendererSetup = new CountDownLatch(1);
            int newWidth = (int) renderContainer.getWidth();
            int newHeight = (int) renderContainer.getHeight();

            if (newWidth != width || newHeight != height) {
                width = newWidth;
                height = newHeight;

                buffer.resize(width, height);
                renderer.resize(width, height);
                Platform.runLater(() -> {
                    renderTarget = new WritableImage(width, height);
                    imageView.setImage(renderTarget);
                    rendererSetup.countDown();
                    isResizing = false;
                });
            } else {
                isResizing = false;
            }
        }
    }

    private void startRenderLoop() {
        renderLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (now - lastFrameTime >= frameDelay && !isResizing) {
                    renderFrame();
                    renderer.update((now - lastFrameTime) / 1E9);
                    lastFrameTime = now;
                }
            }
        };
        renderLoop.start();
    }

    private void renderFrame() {
        if (buffer == null || !buffer.isReady() || renderer == null) return;

        // OpenGL Rendering
        GLContext.getInstance().makeCurrent();

        buffer.bind();
        renderer.render();
        buffer.unbind();

        // System.out.println("Active particles: " + renderer.getParticleRenderer().getActiveParticleCount());

        // Write from OpenGL to JavaFX
        ByteBuffer pixels = buffer.readPixels();

        Platform.runLater(() -> {
            if (renderTarget != null && buffer.getWidth() * buffer.getHeight() * 4 <= pixels.limit()) {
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

    // ───────────────────
    // Editor Functions ──
    // ───────────────────

    @Override
    public void loadFile(File file) {
        // Do not load file
        this.file = file;
        final String id = UUID.randomUUID().toString();
        ProgressNotificationManager manager = ProgressNotificationManager.getInstance();
        ProgressNotification notification = manager.createNotification(id,
                "Loading %s".formatted(file.getName()));
        notification.setIndeterminate(false);
        alamoLoadingThread = new Thread(() -> {
            AlamoParser parser = new AlamoParser();
            parser.setProgressListener((cur, max) -> {
                Platform.runLater(() -> {
                    notification.setProgress((double) cur / max);
                    notification.setMessage("%d / %d Bytes".formatted(cur, max));
                });
            });
            try {
                particle = parser.parseParticle(new FileInputStream(file));
                // ParticleDiagnostics.printReport(particle);
            } catch (IOException e) {
                log.error(e);
                return;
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
            Platform.runLater(() -> {
                if (renderer != null && particle != null) {
                    GLContext.getInstance().makeCurrent();
                    renderer.loadParticleSystem(particle);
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
        // Do not save file
    }

    @Override
    public void saveAs(File file) {
        // Do not save file
    }

    @Override
    public Node getNode() {
        return this;
    }

    @Override
    public boolean hasUnsavedChanges() {
        return false;
    }

    @Override
    public File getCurrentFile() {
        return this.file;
    }

    @Override
    public void dispose() {
        this.file = null;
    }

    @Override
    public void gotoDestination(EditorDestination<?> destination) {
        // There is no line to goto
    }

    @Override
    public void addOnUnsavedChangesListener(Consumer<Boolean> listener) {
        // No changed can be made to that file
    }
}
