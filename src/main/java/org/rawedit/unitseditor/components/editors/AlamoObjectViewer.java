package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.SidebarItem;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Framebuffer;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLMesh;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ModelRenderer;
import org.rawedit.unitseditor.settings.Language;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

public class AlamoObjectViewer extends StackPane implements Editor {

    public static final String NOTIFICATION_ID = "ALAMO_LOADING_%d";
    public static final String ROOT = "ROOT";

    private static final Logger log = Logger.getClientInstance();

    // -------------
    // Components --
    // -------------

    private final List<SidebarItem> items = new ArrayList<>();

    private ResourceBundle bundle;

    private ImageView imageView;
    private WritableImage renderTarget;

    private ToggleButton meshesButton;
    private ToggleButton skeletonButton;
    private TreeView<String> treeView;

    // -------------
    // Attributes --
    // -------------

    // File loading
    private File file;
    private AlamoObjectFile alo;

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

    private boolean isResizing = false;

    // Mouse Input
    private double lastMouseX;
    private double lastMouseY;
    private boolean isDragging = false;

    public AlamoObjectViewer() {
        this.rendererSetup = new CountDownLatch(1);
        initUI();
        initGL();
        initSidebarItems();
    }

    private void initUI() {
        this.bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        this.imageView = new ImageView();

        imageView.fitWidthProperty().bind(widthProperty());
        imageView.fitHeightProperty().bind(heightProperty());

        getChildren().add(imageView);
        setMinSize(0, 0);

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

    private void initSidebarItems() {
        ToggleButton button = new ToggleButton();
        button.getStyleClass().add("icon-button");
        button.setStyle("-fx-padding: 4;");
        SvgImageView svg = new SvgImageView();
        svg.setFitWidth(16);
        svg.setFitHeight(16);
        svg.setPath("/org/rawedit/unitseditor/assets/icons/info.svg");
        button.setGraphic(svg);
        button.setTooltip(new Tooltip("Info"));

        VBox box = new VBox();
        HBox hbox = new HBox();
        hbox.setAlignment(Pos.CENTER_LEFT);
        hbox.setSpacing(8);
        hbox.setPadding(new Insets(8));
        meshesButton = new ToggleButton("Meshes");
        meshesButton.setSelected(true);
        meshesButton.setMaxWidth(Double.MAX_VALUE);
        meshesButton.setOnAction(this::selectMeshes);
        HBox.setHgrow(meshesButton, Priority.ALWAYS);
        skeletonButton = new ToggleButton("Skeleton");
        skeletonButton.setMaxWidth(Double.MAX_VALUE);
        skeletonButton.setOnAction(this::selectSkeleton);
        HBox.setHgrow(skeletonButton, Priority.ALWAYS);
        hbox.getChildren().addAll(meshesButton, skeletonButton);
        treeView = new TreeView<>();
        treeView.setMinWidth(200);
        treeView.setOnMouseClicked(this::onTreeItemClicked);
        VBox.setVgrow(treeView, Priority.ALWAYS);
        box.getChildren().addAll(hbox, treeView);

        SidebarItem info = new SidebarItem(button, box, SidebarItem.RIGHT);

        items.add(info);
    }

    private void loadHierarchy() {
        if (meshesButton.isSelected()) {
            TreeItem<String> root = new TreeItem<>(ROOT);
            treeView.setRoot(root);
            for (GLMesh chunk : renderer.getMeshes()) {
                TreeItem<String> mesh = new TreeItem<>(chunk.getName());
                CheckBox check = new CheckBox();
                check.setSelected(chunk.isVisible());
                check.setMouseTransparent(true);
                mesh.setGraphic(check);
                root.getChildren().add(mesh);
            }
            treeView.setShowRoot(true);
            root.setExpanded(true);
        } else if (skeletonButton.isSelected()) {
            Map<Integer, TreeItem<String>> createdItems = new HashMap<>();
            TreeItem<String> root = new TreeItem<>(ROOT);
            treeView.setRoot(root);
            createdItems.put(0, root);

            List<Bone> bonesVisited = new ArrayList<>();
            int parentIndex = 0;
            while (parentIndex < alo.getBones().size()) {
                root = createdItems.get(parentIndex);
                final int finalParentIndex = parentIndex;
                for (Bone b : alo.getBones().stream().filter(b -> b.getParentIndex() == finalParentIndex).toList()) {
                    if (bonesVisited.contains(b)) continue;
                    bonesVisited.add(b);
                    TreeItem<String> bone = new TreeItem<>(b.getName());
                    createdItems.put(alo.getBones().indexOf(b), bone);
                    root.getChildren().add(bone);
                }
                parentIndex++;
            }

            treeView.getRoot().setExpanded(true);
        }
    }

    @FXML
    private void onTreeItemClicked(MouseEvent event) {
        if (meshesButton.isSelected()) {
            TreeItem<String> selected = treeView.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            int index = treeView.getSelectionModel().getSelectedIndex();

            // Single Click
            if (event.getButton() == MouseButton.PRIMARY && index > 0) {
                GLMesh mesh = renderer.getMeshes().get(index - 1);
                mesh.setVisible(!mesh.isVisible());
                CheckBox check = (CheckBox) selected.getGraphic();
                check.setSelected(mesh.isVisible());
            }
        }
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
            isResizing = true;
            rendererSetup = new CountDownLatch(1);
            int newWidth = (int) getWidth();
            int newHeight = (int) getHeight();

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
                    renderer.increaseTime(now - lastFrameTime);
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

    // ------------
    // FX Events --
    // ------------

    @FXML
    private void selectMeshes(ActionEvent event) {
        skeletonButton.setSelected(false);
        meshesButton.setSelected(true);
        loadHierarchy();
    }

    @FXML
    private void selectSkeleton(ActionEvent event) {
        skeletonButton.setSelected(true);
        meshesButton.setSelected(false);
        loadHierarchy();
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
            alo = null;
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
            Platform.runLater(() -> {
                if (renderer != null && alo != null) {
                    GLContext.getInstance().makeCurrent();
                    renderer.loadModel(alo, Instance.project.data());
                    startRenderLoop();
                    loadHierarchy();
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
    public SidebarItem[] sidebarItems() {
        return this.items.toArray(SidebarItem[]::new);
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

        file = null;
        alo = null;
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
