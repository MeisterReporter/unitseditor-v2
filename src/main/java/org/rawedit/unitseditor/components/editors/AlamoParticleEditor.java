package org.rawedit.unitseditor.components.editors;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.apache.commons.lang3.StringUtils;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.CurveEditor;
import org.rawedit.unitseditor.components.SvgImageView;
import org.rawedit.unitseditor.editor.Editor;
import org.rawedit.unitseditor.editor.EditorDestination;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.InterpolationType;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Track;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Framebuffer;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.AlamoRenderer;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.util.CustomMath;
import org.rawedit.unitseditor.util.FXUtil;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

public class AlamoParticleEditor extends HBox implements Editor {

    private static final Logger log = Logger.getClientInstance();

    private ResourceBundle bundle;

    // ─────────────
    // Components ──
    // ─────────────

    // Outliner
    @FXML
    private ListView<ParticleEmitterItem> listViewOutliner;
    @FXML
    private Button buttonAddEmitter;
    @FXML
    private Button buttonRemoveEmitter;
    @FXML
    private Button buttonChangeVisibility;
    @FXML
    private Button buttonShowAll;
    @FXML
    private Button buttonHideAll;

    // Emitter Settings
    @FXML
    private TextField textFieldEmitterName;
    @FXML
    private Spinner<Double> spinnerInitialSpawnDelay;
    @FXML
    private Spinner<Double> spinnerSkipTime;
    @FXML
    private Spinner<Double> spinnerFreezeTime;
    @FXML
    private RadioButton radioBurstsMode;
    @FXML
    private RadioButton radioContinuousStream;
    @FXML
    private RadioButton radioWeatherParticle;

    // Generation
    private ToggleGroup toggleGroupGenerationMode;
    // Burst Mode
    @FXML
    private VBox boxBurstMode;
    @FXML
    private Spinner<Integer> spinnerBursts;
    @FXML
    private Spinner<Double> spinnerBurstDelay;
    @FXML
    private Spinner<Integer> spinnerParticlesPerBurst;
    // Continuous Stream
    @FXML
    private VBox boxContinuousStream;
    @FXML
    private Spinner<Integer> spinnerParticlesPerSecond;
    // Weather Particle
    @FXML
    private VBox boxWeatherParticle;
    @FXML
    private Spinner<Integer> spinnerParticles;
    @FXML
    private Spinner<Double> spinnerDistanceFromCamera;
    @FXML
    private Spinner<Double> spinnerCubeSize;
    // Lifetime
    @FXML
    private Spinner<Double> spinnerMaximumLifetime;
    @FXML
    private Spinner<Double> spinnerMinimumLifetime;

    // Connections
    @FXML
    private CheckBox checkBoxLinkParticles;
    @FXML
    private ComboBox<String> comboBoxEmitMode;
    @FXML
    private Spinner<Double> spinnerEmitOffset;

    // Render Preview
    @FXML
    private AnchorPane renderContainer;
    @FXML
    private ImageView imageView;
    private WritableImage renderTarget;

    @FXML
    private CurveEditor curveRed;
    @FXML
    private CurveEditor curveGreen;
    @FXML
    private CurveEditor curveBlue;
    @FXML
    private CurveEditor curveAlpha;
    @FXML
    private CurveEditor curveScale;
    @FXML
    private CurveEditor curveIndex;
    @FXML
    private CurveEditor curveRotationSpeed;

    // ─────────────
    // Attributes ──
    // ─────────────

    private File file;

    private ParticleFile particle;
    private Thread alamoLoadingThread;

    private int lastSelectedIndex = 0;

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
            HBox root = loader.load();
            getChildren().setAll(root.getChildren());
            getStyleClass().setAll(root.getStyleClass());
            setStyle(root.getStyle());
            setSpacing(root.getSpacing());
            setPadding(root.getPadding());
            this.setMinWidth(100);
            this.setMinHeight(0);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load UnitEditor.fxml", e);
        }

        imageView.fitWidthProperty().bind(renderContainer.widthProperty());
        imageView.fitHeightProperty().bind(renderContainer.heightProperty());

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

        // Initialize UI Elements
        listViewOutliner.setCellFactory(lv -> new ListCell<>() {

            private ImageView imageView = new ImageView();

            @Override
            protected void updateItem(ParticleEmitterItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                ParticleEmitter emitter = particle.getEmitters().get(listViewOutliner.getItems().indexOf(item));
                // Decide which icon to display
                String iconPath;
                if (item.getMode() == ParticleEmitterItem.MODE_DEATH) {
                    iconPath = item.enabled ? "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_death.png"
                            : "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_death_disabled.png";
                } else if (emitter.getProperties().isInBursts() && emitter.getProperties().getNumBursts() > 0) {
                    iconPath = item.enabled ? "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_sum.png"
                            : "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_sum_disabled.png";
                } else if (emitter.getProperties().isWeatherParticle()) {
                    iconPath = item.enabled ? "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_weather.png"
                            : "org/rawedit/unitseditor/assets/icons/particle_editor/particle_weather_disabled.png";
                } else {
                    iconPath = item.enabled ? "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_infinity.png"
                            : "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_infinity_disabled.png";
                }
                // Calculate Indentation for child elements
                int count = 0;
                ParticleEmitterItem parent = item;
                while (parent.getParentIndex() >= 0) {
                    count++;
                    parent = listViewOutliner.getItems().get(parent.getParentIndex());
                }
                String indent = StringUtils.repeat("   ", count);
                // Update UI
                setText(indent + item.getName());
                imageView.setImage(new Image(iconPath));
                setGraphic(imageView);
            }
        });
        listViewOutliner.getSelectionModel().selectedIndexProperty().addListener((obs, oldIndex, newIndex) -> {
            lastSelectedIndex = newIndex.intValue();
            updateDetails(lastSelectedIndex);
        });

        toggleGroupGenerationMode = new ToggleGroup();
        toggleGroupGenerationMode.getToggles().addAll(radioBurstsMode, radioContinuousStream, radioWeatherParticle);
        toggleGroupGenerationMode.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            boxBurstMode.setDisable(true);
            boxContinuousStream.setDisable(true);
            boxWeatherParticle.setDisable(true);
            if (newToggle == radioBurstsMode) {
                boxBurstMode.setDisable(false);
            } else if (newToggle == radioContinuousStream) {
                boxContinuousStream.setDisable(false);
            } else if (newToggle == radioWeatherParticle) {
                boxWeatherParticle.setDisable(false);
            }
        });
        radioBurstsMode.setToggleGroup(toggleGroupGenerationMode);
        radioContinuousStream.setToggleGroup(toggleGroupGenerationMode);
        radioWeatherParticle.setToggleGroup(toggleGroupGenerationMode);
        toggleGroupGenerationMode.selectToggle(radioContinuousStream);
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
        renderContainer.setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                isDragging = true;
                lastMouseX = event.getX();
                lastMouseY = event.getY();
            }
        });

        renderContainer.setOnMouseReleased(event -> {
            isDragging = false;
        });

        renderContainer.setOnMouseDragged(event -> {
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
        renderContainer.addEventFilter(ScrollEvent.SCROLL, event -> {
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
                    // Set the border radius of the image view
                    FXUtil.cornerImageView(imageView, new Insets(12));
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
    // Update Functions ──
    // ───────────────────

    private void updateUI() {
        updateListView();
    }

    private void updateListView() {
        listViewOutliner.getItems().clear();

        List<ParticleEmitterItem> items = particle.getEmitters().stream()
                .map(emitter -> {
                    if (emitter.getConnections().hasDeathEmitter()) {
                        return ParticleEmitterItem.of(emitter.getName(),
                                emitter.getConnections().getDeathEmitterIndex(), ParticleEmitterItem.MODE_DEATH);
                    }
                    if (emitter.getConnections().hasBirthEmitter()) {
                        return ParticleEmitterItem.of(emitter.getName(),
                                emitter.getConnections().getBirthEmitterIndex(), ParticleEmitterItem.MODE_LIFETIME);
                    }
                    return ParticleEmitterItem.of(emitter.getName());
                })
                .toList();
        listViewOutliner.getItems().addAll(items);
        listViewOutliner.getSelectionModel().select(lastSelectedIndex < items.size() ? lastSelectedIndex : 0);
    }

    private void updateDetails(int idx) {
        ParticleEmitter emitter = particle.getEmitters().get(idx);
        updateDetailsBasic(emitter);
        updateDetailsAppearance(emitter);
        updateDetailsPhysics(emitter);

        updateTracks(emitter);

        enableControls(emitter);

        updateStatus(idx);
    }

    private void updateDetailsBasic(ParticleEmitter emitter) {
        textFieldEmitterName.setText(emitter.getName());
        EmitterProperties properties = emitter.getProperties();
        spinnerInitialSpawnDelay.getValueFactory().setValue((double) properties.getInitialDelay());
        spinnerSkipTime.getValueFactory().setValue((double) properties.getSkipTime());
        spinnerFreezeTime.getValueFactory().setValue((double) properties.getFreezeTime());

        if (properties.isInBursts() || emitter.getConnections().hasDeathEmitter()) {
            toggleGroupGenerationMode.selectToggle(radioBurstsMode);
            spinnerBursts.getValueFactory().setValue(properties.getNumBursts());
            spinnerBurstDelay.getValueFactory().setValue((double) properties.getBurstDelay());
            spinnerParticlesPerBurst.getValueFactory().setValue(properties.getNumParticlesPerBurst());
        } else if (properties.isWeatherParticle()) {
            toggleGroupGenerationMode.selectToggle(radioWeatherParticle);
            spinnerParticles.getValueFactory().setValue(properties.getNumParticlesPerSecond());
            spinnerDistanceFromCamera.getValueFactory().setValue((double) properties.getWeatherCubeDistance());
            spinnerCubeSize.getValueFactory().setValue((double) properties.getWeatherCubeSize());
        } else {
            toggleGroupGenerationMode.selectToggle(radioContinuousStream);
            spinnerParticlesPerSecond.getValueFactory().setValue(properties.getNumParticlesPerSecond());
        }
        spinnerMaximumLifetime.getValueFactory().setValue((double) properties.getLifetime());
        spinnerMinimumLifetime.getValueFactory().setValue((1.0 - properties.getRandomizedLifetime()) * 100.0);

        checkBoxLinkParticles.setSelected(properties.isLinkToSystem());
    }

    private void updateDetailsAppearance(ParticleEmitter emitter) {

    }

    private void updateDetailsPhysics(ParticleEmitter emitter) {

    }

    private void updateTracks(ParticleEmitter emitter) {
        TrackSet tracks = emitter.getTracks();

        loadColorTrack(curveRed, tracks.getRed());
        loadColorTrack(curveGreen, tracks.getGreen());
        loadColorTrack(curveBlue, tracks.getBlue());
        loadColorTrack(curveAlpha, tracks.getAlpha());
        loadFloatTrack(curveScale, tracks.getScale());
        loadFloatTrack(curveIndex, tracks.getTextureIndex());
        loadFloatTrack(curveRotationSpeed, tracks.getRotationSpeed());
    }


    private <T extends Number> void loadColorTrack(CurveEditor editor, Track<T> track) {
        editor.setXMin(0);
        editor.setXMax(100);
        editor.setXStep(10);
        editor.setYMin(0);
        editor.setYMax(255);
        editor.setYStep(50);
        loadTrackPoints(editor, track);
    }

    private <T extends Number> void loadFloatTrack(CurveEditor editor, Track<T> track) {
        editor.setXMin(0);
        editor.setXMax(100);
        editor.setXStep(10);

        // Compute Y range from actual data
        double min = track.getFirstKey().doubleValue();
        double max = track.getFirstKey().doubleValue();
        min = Math.min(min, track.getLastKey().doubleValue());
        max = Math.max(max, track.getLastKey().doubleValue());
        for (Keyframe<T> kf : track.getKeyframes()) {
            min = Math.min(min, kf.getValue().doubleValue());
            max = Math.max(max, kf.getValue().doubleValue());
        }
        double range = (max - min);
        if (range == 0) range = Math.max(Math.abs(max), 1.0);
        double padding = range * 0.2;
        double yStep = Math.max(CustomMath.round(range / 5.0, 2), 0.01);

        editor.setYMin(CustomMath.round(min - padding, 2));
        editor.setYMax(CustomMath.round(max + padding, 2));
        editor.setYStep(yStep);

        loadTrackPoints(editor, track);
    }

    private <T extends Number> void loadTrackPoints(CurveEditor editor, Track<T> track) {
        CurveEditor.InterpolationType interpType = mapInterpolationType(track.getInterpolation());

        ObservableList<XYChart.Data<Number, Number>> points = FXCollections.observableArrayList();
        points.add(new XYChart.Data<>(0.0, track.getFirstKey().doubleValue()));
        for (Keyframe<T> kf : track.getKeyframes()) {
            points.add(new XYChart.Data<>((double) kf.getTime() * 100.0, kf.getValue().doubleValue()));
        }
        points.add(new XYChart.Data<>(100.0, track.getLastKey().doubleValue()));

        editor.setPoints(points);

        // Apply the track's global interpolation type to every outgoing segment
        var editorPoints = editor.getPoints();
        for (int i = 0; i < editorPoints.size() - 1; i++) {
            editor.setPointInterpolationType(editorPoints.get(i), interpType);
        }
    }

    private CurveEditor.InterpolationType mapInterpolationType(InterpolationType type) {
        return switch (type) {
            case LINEAR -> CurveEditor.InterpolationType.LINEAR;
            case SMOOTH -> CurveEditor.InterpolationType.SMOOTH;
            case STEP -> CurveEditor.InterpolationType.STEP;
        };
    }

    private void enableControls(ParticleEmitter emitter) {
        EmitterProperties properties = emitter.getProperties();
        spinnerSkipTime.setDisable(properties.isWeatherParticle());
        spinnerFreezeTime.setDisable(properties.isWeatherParticle());

        boolean isDeathEmitter = emitter.getConnections().hasDeathEmitter();
        radioBurstsMode.setDisable(isDeathEmitter);
        radioContinuousStream.setDisable(isDeathEmitter);
        radioWeatherParticle.setDisable(isDeathEmitter);
        boxBurstMode.setDisable(isDeathEmitter);
        spinnerParticlesPerBurst.setDisable(false);
        boxContinuousStream.setDisable(isDeathEmitter);
        boxWeatherParticle.setDisable(isDeathEmitter);

        checkBoxLinkParticles.setDisable(properties.isWeatherParticle());
        comboBoxEmitMode.setDisable(properties.isWeatherParticle());
        int emitMode = comboBoxEmitMode.getSelectionModel().getSelectedIndex();
        spinnerEmitOffset.getParent().setDisable(properties.isWeatherParticle() || emitMode <= 0);
    }

    private void updateStatus(int idx) {
        ParticleEmitterItem item = listViewOutliner.getItems().get(idx);
        SvgImageView icon = new SvgImageView();
        icon.setFitHeight(16);
        icon.setFitWidth(16);
        if (item.enabled) {
            icon.setPath("/org/rawedit/unitseditor/assets/icons/visibility.svg");
        } else {
            icon.setPath("/org/rawedit/unitseditor/assets/icons/visibility_off.svg");
        }
        buttonChangeVisibility.setGraphic(icon);
    }

    // ───────────────────
    // Java FX Bindings ──
    // ───────────────────

    @FXML
    private void onAddEmitter() {

    }

    @FXML
    private void onRemoveEmitter() {

    }

    @FXML
    private void onChangeVisibility() {
        ParticleEmitterItem item = listViewOutliner.getItems().get(lastSelectedIndex);
        item.enabled = !item.enabled;
        ParticleEmitter emitter = particle.getEmitters().get(lastSelectedIndex);
        if (item.enabled) {
            renderer.getParticleRenderer().showEmitter(emitter);
        } else {
            renderer.getParticleRenderer().hideEmitter(emitter);
        }
        updateStatus(lastSelectedIndex);
        listViewOutliner.refresh();
    }

    @FXML
    private void onShowAll() {
        for (int i = 0; i < listViewOutliner.getItems().size(); i++) {
            ParticleEmitterItem item = listViewOutliner.getItems().get(i);
            item.enabled = true;
            ParticleEmitter emitter = particle.getEmitters().get(i);
            renderer.getParticleRenderer().showEmitter(emitter);
        }
        updateStatus(lastSelectedIndex);
        listViewOutliner.refresh();
    }

    @FXML
    private void onHideAll() {
        for (int i = 0; i < listViewOutliner.getItems().size(); i++) {
            ParticleEmitterItem item = listViewOutliner.getItems().get(i);
            item.enabled = false;
            ParticleEmitter emitter = particle.getEmitters().get(i);
            renderer.getParticleRenderer().hideEmitter(emitter);
        }
        updateStatus(lastSelectedIndex);
        listViewOutliner.refresh();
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
                updateUI();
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

    // ────────────────
    // Inner Classes ──
    // ────────────────

    private static class ParticleEmitterItem {

        public static final int MODE_NONE = 0;
        public static final int MODE_LIFETIME = 1;
        public static final int MODE_DEATH = 2;

        private String name;
        private int parentIndex;
        private int mode;
        private boolean enabled;

        private ParticleEmitterItem(String name, int parent, int mode) {
            this.name = name;
            this.parentIndex = parent;
            this.mode = mode;
            this.enabled = true;
        }

        public static ParticleEmitterItem of(String name) {
            return new ParticleEmitterItem(name, -1, MODE_NONE);
        }

        public static ParticleEmitterItem of(String name, int parentIndex, int mode) {
            return new ParticleEmitterItem(name, parentIndex, mode);
        }

        // ─────────
        // Getter ──
        // ─────────

        public String getName() {
            return name;
        }

        public int getParentIndex() {
            return parentIndex;
        }

        public int getMode() {
            return mode;
        }
    }
}
