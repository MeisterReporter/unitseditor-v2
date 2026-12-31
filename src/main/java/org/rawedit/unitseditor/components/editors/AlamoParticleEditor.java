package org.rawedit.unitseditor.components.editors;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.unitseditor.components.CurveEditor;
import org.rawedit.unitseditor.components.editors.alamo.AlamoEditor;
import org.rawedit.unitseditor.components.editors.alamo.EditorButtons;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.EmitterConnections;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.BoxPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CubePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CylinderPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.ExactPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroupSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroupType;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.SpherePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer.ParticleRenderer;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.InterpolationType;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Track;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.AlamoRenderer;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Edits Alamo particle systems (.alo) with a live preview. The list shows the system and its emitters; an emitter that is
 * started by another one hangs below it. The values that change over the life of a particle are curves below the view.
 */
public class AlamoParticleEditor extends AlamoEditor<ParticleFile> {

    private static final String ICONS = "/org/rawedit/unitseditor/assets/icons/particle_editor/particle_";
    private static final Map<String, Image> IMAGES = new ConcurrentHashMap<>();

    /**
     * Names of the tracks in file order, as used in the resource bundle.
     */
    private static final List<String> TRACKS = List.of("red", "green", "blue", "alpha", "scale", "index", "rotation");
    private static final int COLOR_TRACKS = 4;
    private static final int BLEND_MODES = 14;
    private static final int GRADIENT_STEPS = 24;

    private final TreeView<Object> tree = new TreeView<>();
    private final Button duplicateButton;
    private final Button removeButton;

    // Tracks
    private final CurveEditor curve = new CurveEditor();
    private final Region gradient = new Region();
    private final VBox trackPanel = new VBox();
    private int shownTrack = 0;

    // Preview
    private final Label particleCount = new Label();
    private final Set<ParticleEmitter> hiddenEmitters = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean needsReload = false;
    private boolean paused = false;
    private double sinceCount = 0;

    public AlamoParticleEditor() {
        tree.setCellFactory(ignored -> new EmitterCell());
        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> onSelected());

        duplicateButton = EditorButtons.button("content_copy", text("particle.duplicate"), this::duplicateEmitter);
        removeButton = EditorButtons.button("delete", text("particle.remove"), this::removeEmitter);
        setElements(text("particle.elements"), tree,
                EditorButtons.button("visibility_all", text("particle.show_all"), () -> showAll(true)),
                EditorButtons.button("visibility_off_all", text("particle.hide_all"), () -> showAll(false)),
                EditorButtons.button("add", text("particle.add"), this::addEmitter),
                duplicateButton, removeButton);

        particleCount.getStyleClass().add("muted");
        viewport.addTools(
                EditorButtons.button("skip_previous", text("particle.restart"), this::reloadPreview),
                EditorButtons.toggle("pause", text("play.pause"), false, value -> paused = value),
                EditorButtons.toggle("curve_interpolate_smooth", text("particle.show_tracks"), true, value -> {
                    trackPanel.setVisible(value);
                    trackPanel.setManaged(value);
                }),
                particleCount);
        viewport.setOnFrame(this::updatePreview);

        createTrackPanel();
        viewBox.getChildren().add(trackPanel);
    }

    private void createTrackPanel() {
        ToggleGroup group = new ToggleGroup();
        HBox selector = new HBox(4);
        selector.setAlignment(Pos.CENTER_LEFT);
        selector.setPadding(new Insets(8, 8, 0, 8));
        for (int i = 0; i < TRACKS.size(); i++) {
            int index = i;
            ToggleButton button = new ToggleButton(text("track." + TRACKS.get(i)));
            button.setStyle("-fx-padding: 2 8 2 8;");
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setToggleGroup(group);
            button.setSelected(i == 0);
            button.setOnAction(event -> {
                // One track is always shown
                button.setSelected(true);
                shownTrack = index;
                curve.clearSelection();
                showTrack();
            });
            selector.getChildren().add(button);
        }
        gradient.setMinSize(20, 16);
        gradient.setMaxHeight(16);
        HBox.setHgrow(gradient, Priority.ALWAYS);
        selector.getChildren().add(gradient);

        curve.setOnEdited(this::onCurveEdited);
        VBox.setVgrow(curve, Priority.ALWAYS);
        trackPanel.getChildren().addAll(selector, curve);
        trackPanel.setPrefHeight(270);
        trackPanel.setMinHeight(180);
    }

    // ----------
    // Loading --
    // ----------

    @Override
    protected ParticleFile parse(File file, byte[] bytes) throws IOException {
        return new AlamoParser().parseParticle(bytes);
    }

    @Override
    protected byte[] write(ParticleFile particle) {
        return AlamoWriter.writeParticle(particle);
    }

    @Override
    protected void onLoaded(ParticleFile particle) {
        hiddenEmitters.clear();
        reloadPreview();
        float[] space = ParticleRenderer.estimateBounds(particle);
        if (space == null) viewport.frame(new Vector3f(), 10);
        else viewport.frame(new Vector3f(space[0], space[1], space[2]), Math.clamp(space[3] * 1.1f, 3, 2000));
        buildTree(particle.getEmitterCount() > 0 ? particle.getEmitters().getFirst() : particle);
    }

    @Override
    protected void onReverted() {
        buildTree(selectedElement());
        reloadPreview();
    }

    // ----------
    // Preview --
    // ----------

    /**
     * Starts the preview from the beginning before the next frame. Textures and spawn rates are only read then, all other
     * properties take effect while it runs.
     */
    private void reloadPreview() {
        needsReload = true;
    }

    private void updatePreview(double seconds) {
        AlamoRenderer renderer = viewport.getRenderer();
        if (renderer == null || getContent() == null) return;
        if (needsReload) {
            needsReload = false;
            viewport.showMessage(null);
            renderer.loadParticleSystem(getContent());
            hiddenEmitters.forEach(renderer.getParticleRenderer()::hideEmitter);
        }
        ParticleRenderer particles = renderer.getParticleRenderer();
        if (particles == null) return;
        if (paused && !particles.isPaused()) particles.pause();
        if (!paused && particles.isPaused()) particles.resume();

        sinceCount += seconds;
        if (sinceCount > 0.25) {
            sinceCount = 0;
            particleCount.setText(text("particle.count").formatted(particles.getActiveParticleCount()));
        }
    }

    private void setShown(ParticleEmitter emitter, boolean shown) {
        if (shown == !hiddenEmitters.contains(emitter)) return;
        AlamoRenderer renderer = viewport.getRenderer();
        ParticleRenderer particles = renderer != null ? renderer.getParticleRenderer() : null;
        if (shown) {
            hiddenEmitters.remove(emitter);
            if (particles != null) particles.showEmitter(emitter);
        } else {
            hiddenEmitters.add(emitter);
            if (particles != null) particles.hideEmitter(emitter);
        }
    }

    private void showAll(boolean shown) {
        if (getContent() == null) return;
        getContent().getEmitters().forEach(emitter -> setShown(emitter, shown));
        tree.refresh();
    }

    // -----------
    // Emitters --
    // -----------

    private Object selectedElement() {
        TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
        return item != null ? item.getValue() : null;
    }

    private void buildTree(Object selected) {
        ParticleFile particle = getContent();
        List<ParticleEmitter> emitters = particle.getEmitters();
        TreeItem<Object> root = new TreeItem<>(particle);
        root.setExpanded(true);

        List<TreeItem<Object>> items = new ArrayList<>();
        for (ParticleEmitter emitter : emitters) {
            TreeItem<Object> item = new TreeItem<>(emitter);
            item.setExpanded(true);
            items.add(item);
        }
        for (int i = 0; i < items.size(); i++) {
            int parent = findParent(emitters, i);
            (parent >= 0 ? items.get(parent) : root).getChildren().add(items.get(i));
        }
        tree.setRoot(root);
        TreeItem<Object> selectedItem = root;
        for (TreeItem<Object> item : items) {
            if (item.getValue() == selected) selectedItem = item;
        }
        tree.getSelectionModel().select(selectedItem);
        onSelected();
    }

    /**
     * Finds the emitter that starts another one.
     *
     * @return its index, or -1 if the emitter starts by itself or the emitters start each other in a circle
     */
    private static int findParent(List<ParticleEmitter> emitters, int index) {
        int parent = findSource(emitters, index);
        int current = parent;
        for (int i = 0; i <= emitters.size() && current >= 0; i++) {
            if (current == index || i == emitters.size()) return -1;
            current = findSource(emitters, current);
        }
        return parent;
    }

    private static int findSource(List<ParticleEmitter> emitters, int index) {
        for (int i = 0; i < emitters.size(); i++) {
            EmitterConnections connections = emitters.get(i).getConnections();
            if (connections.getDeathEmitterIndex() == index || connections.getBirthEmitterIndex() == index) return i;
        }
        return -1;
    }

    /**
     * Changes the list of emitters and remembers how to get back.
     */
    private void rearrange(Runnable change, Object selected) {
        ParticleFile particle = getContent();
        ParticleFile.Arrangement before = particle.getArrangement();
        change.run();
        ParticleFile.Arrangement after = particle.getArrangement();
        history.perform(null, () -> particle.restore(after), () -> particle.restore(before));
        reloadPreview();
        buildTree(selected);
    }

    private void addEmitter() {
        if (getContent() == null) return;
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName(text("particle.new_emitter"));
        emitter.getProperties().setNumParticlesPerSecond(20);
        rearrange(() -> getContent().insertEmitter(getContent().getEmitterCount(), emitter), emitter);
    }

    private void duplicateEmitter() {
        if (!(selectedElement() instanceof ParticleEmitter emitter)) return;
        ParticleEmitter copy = emitter.copy();
        copy.setName(text("particle.copy_name").formatted(emitter.getName()));
        // At the end, so that the indices in the copied connections stay right
        rearrange(() -> getContent().insertEmitter(getContent().getEmitterCount(), copy), copy);
    }

    private void removeEmitter() {
        if (!(selectedElement() instanceof ParticleEmitter emitter)) return;
        int index = getContent().getEmitters().indexOf(emitter);
        rearrange(() -> getContent().removeEmitter(emitter), index > 0
                ? getContent().getEmitters().get(index - 1) : getContent());
    }

    /**
     * An emitter with an icon for the way it spawns particles. A click on the icon shows or hides it in the preview.
     */
    private final class EmitterCell extends TreeCell<Object> {

        private final ImageView icon = new ImageView();
        private final HBox iconBox = new HBox(icon);

        private EmitterCell() {
            icon.setFitWidth(16);
            icon.setFitHeight(16);
            iconBox.setAlignment(Pos.CENTER);
            iconBox.setPickOnBounds(true);
            iconBox.setOnMousePressed(event -> {
                if (event.getButton() != MouseButton.PRIMARY || !(getItem() instanceof ParticleEmitter emitter)) return;
                setShown(emitter, hiddenEmitters.contains(emitter));
                getTreeView().refresh();
                event.consume();
            });
            setContentDisplay(ContentDisplay.LEFT);
        }

        @Override
        protected void updateItem(Object element, boolean empty) {
            super.updateItem(element, empty);
            setOpacity(1);
            switch (empty ? null : element) {
                case ParticleEmitter emitter -> {
                    boolean hidden = hiddenEmitters.contains(emitter);
                    setText(emitter.getName());
                    icon.setImage(image(iconOf(emitter) + (hidden ? "_disabled" : "")));
                    setGraphic(iconBox);
                    if (hidden) setOpacity(0.5);
                }
                case ParticleFile particle -> {
                    setText(particle.getName().isEmpty() ? getCurrentFile().getName() : particle.getName());
                    setGraphic(null);
                }
                case null, default -> {
                    setText(null);
                    setGraphic(null);
                }
            }
        }

        private String iconOf(ParticleEmitter emitter) {
            int index = getContent() != null ? getContent().getEmitters().indexOf(emitter) : -1;
            boolean startedByDeath = index >= 0 && getContent().getEmitters().stream()
                    .anyMatch(other -> other.getConnections().getDeathEmitterIndex() == index);
            if (startedByDeath) return "death";
            if (emitter.getProperties().isWeatherParticle()) return "weather";
            return emitter.getProperties().isInBursts() && emitter.getProperties().getNumBursts() > 0
                    ? "sum" : "infinity";
        }
    }

    private static Image image(String name) {
        return IMAGES.computeIfAbsent(name, key -> new Image(ICONS + key + ".png"));
    }

    private void onSelected() {
        Object element = selectedElement();
        boolean isEmitter = element instanceof ParticleEmitter;
        duplicateButton.setDisable(!isEmitter);
        removeButton.setDisable(!isEmitter);
        trackPanel.setDisable(!isEmitter);
        if (element == null) return;
        showProperties();
        if (isEmitter) showTrack();
    }

    // -------------
    // Properties --
    // -------------

    private void showProperties() {
        Object element = selectedElement();
        properties.show(element, () -> {
            if (element instanceof ParticleEmitter emitter) {
                showEmitter(emitter);
            } else {
                showSystem(getContent());
            }
        });
    }

    private void showSystem(ParticleFile particle) {
        properties.section(text("section.system"));
        properties.text(text("field.name"), particle.getName(), name ->
                history.change(null, particle.getName(), name, value -> {
                    particle.setName(value);
                    tree.refresh();
                }));
        properties.check(text("system.persist"), particle.isPersist(), value ->
                history.change(null, particle.isPersist(), value, particle::setPersist));
        properties.hint(text("system.persist_hint"));
        properties.info(text("system.emitters"), Integer.toString(particle.getEmitterCount()));
    }

    private void showEmitter(ParticleEmitter emitter) {
        Fields fields = new Fields(emitter.getProperties());

        properties.section(text("section.general"));
        properties.text(text("field.name"), emitter.getName(), name ->
                history.change(null, emitter.getName(), name, value -> {
                    emitter.setName(value);
                    tree.refresh();
                }));
        texture("emitter.color_texture", emitter.getColorTexture(), emitter::setColorTexture);
        texture("emitter.depth_texture", emitter.getBumpDepthTexture(), emitter::setBumpDepthTexture);

        showSpawning(emitter, fields);
        showLifetime(emitter);

        properties.section(text("section.position"));
        showGroup(emitter, "position", PropertyGroupSet::getPosition, PropertyGroupSet::setPosition);
        fields.choice("emitter.emit_mode", 4, EmitterProperties::getEmitMode, EmitterProperties::setEmitMode, true);
        if (emitter.getProperties().getEmitMode() != 0) {
            fields.number("emitter.emit_offset", 0.1, EmitterProperties::getEmitOffset,
                    EmitterProperties::setEmitOffset);
        }

        properties.section(text("section.motion"));
        showGroup(emitter, "speed", PropertyGroupSet::getInitialSpeed, PropertyGroupSet::setInitialSpeed);
        fields.number("emitter.radial_speed", 1, EmitterProperties::getRadialSpeed,
                EmitterProperties::setRadialSpeed);
        Vector3f acceleration = emitter.getProperties().getAcceleration();
        properties.vector(text("emitter.acceleration"),
                new float[]{acceleration.x(), acceleration.y(), acceleration.z()}, 1, value ->
                        history.change(List.of(emitter, "acceleration"), emitter.getProperties().getAcceleration(),
                                new Vector3f(value), emitter.getProperties()::setAcceleration));
        fields.check("emitter.object_space", EmitterProperties::isObjectSpaceAcceleration,
                EmitterProperties::setObjectSpaceAcceleration, false);
        fields.number("emitter.radial_acceleration", 1, EmitterProperties::getOutwardAcceleration,
                EmitterProperties::setOutwardAcceleration);
        fields.number("emitter.gravity", 1, EmitterProperties::getGravity, EmitterProperties::setGravity);
        fields.check("emitter.wind", EmitterProperties::isAffectedByWind, EmitterProperties::setAffectedByWind, false);
        fields.check("emitter.link", EmitterProperties::isLinkToSystem, EmitterProperties::setLinkToSystem, false);
        fields.check("emitter.use_parent_speed", EmitterProperties::isUseEmitterSpeedMult,
                EmitterProperties::setUseEmitterSpeedMult, true);
        if (emitter.getProperties().isUseEmitterSpeedMult()) {
            fields.number("emitter.parent_speed", 0.1, EmitterProperties::getEmitterSpeedMult,
                    EmitterProperties::setEmitterSpeedMult);
        }

        showAppearance(emitter, fields);

        properties.section(text("section.connections"));
        properties.hint(text("emitter.connections_hint"));
        connection("emitter.on_birth", emitter, EmitterConnections::getBirthEmitterIndex,
                EmitterConnections::setBirthEmitterIndex);
        connection("emitter.on_death", emitter, EmitterConnections::getDeathEmitterIndex,
                EmitterConnections::setDeathEmitterIndex);

        properties.section(text("section.ground"), false);
        fields.choice("emitter.ground", 4, EmitterProperties::getGroundInteraction,
                EmitterProperties::setGroundInteraction, false);
        fields.number("emitter.bounciness", 0.1, EmitterProperties::getBounciness, EmitterProperties::setBounciness);
        fields.check("emitter.wind_disturbance", EmitterProperties::isWindDisturbance,
                EmitterProperties::setWindDisturbance, false);
    }

    private void showSpawning(ParticleEmitter emitter, Fields fields) {
        EmitterProperties values = emitter.getProperties();
        properties.section(text("section.spawning"));
        int mode = values.isWeatherParticle() ? 2 : values.isInBursts() ? 1 : 0;
        properties.choice(text("emitter.spawn_mode"), choices("emitter.spawn_mode", 3), mode, selected -> {
            boolean[] before = {values.isInBursts(), values.isWeatherParticle()};
            history.change(null, before, new boolean[]{selected == 1, selected == 2}, flags -> {
                values.setInBursts(flags[0]);
                values.setWeatherParticle(flags[1]);
                reloadPreview();
                tree.refresh();
            });
            showProperties();
        });
        if (mode == 1) {
            fields.integer("emitter.bursts", -1, EmitterProperties::getNumBursts, EmitterProperties::setNumBursts);
            fields.spawnNumber("emitter.burst_delay", 0.1, EmitterProperties::getBurstDelay,
                    EmitterProperties::setBurstDelay);
            fields.integer("emitter.per_burst", 0, EmitterProperties::getNumParticlesPerBurst,
                    EmitterProperties::setNumParticlesPerBurst);
        } else {
            fields.integer(mode == 2 ? "emitter.weather_particles" : "emitter.per_second", 0,
                    EmitterProperties::getNumParticlesPerSecond, EmitterProperties::setNumParticlesPerSecond);
        }
        if (mode == 2) {
            fields.number("emitter.weather_size", 10, EmitterProperties::getWeatherCubeSize,
                    EmitterProperties::setWeatherCubeSize);
            fields.number("emitter.weather_distance", 10, EmitterProperties::getWeatherCubeDistance,
                    EmitterProperties::setWeatherCubeDistance);
            fields.number("emitter.weather_fadeout", 10, EmitterProperties::getWeatherFadeoutDistance,
                    EmitterProperties::setWeatherFadeoutDistance);
        }
        fields.spawnNumber("emitter.initial_delay", 0.1, EmitterProperties::getInitialDelay,
                EmitterProperties::setInitialDelay);
        fields.spawnNumber("emitter.skip_time", 0.1, EmitterProperties::getSkipTime, EmitterProperties::setSkipTime);
        fields.spawnNumber("emitter.freeze_time", 0.1, EmitterProperties::getFreezeTime,
                EmitterProperties::setFreezeTime);
    }

    private record Lifetime(float maximum, float randomShare, PropertyGroup group) {
    }

    private void showLifetime(ParticleEmitter emitter) {
        EmitterProperties values = emitter.getProperties();
        properties.section(text("section.lifetime"));
        properties.number(text("emitter.lifetime"), values.getLifetime(), 0.001, 100000, 0.1, value ->
                changeLifetime(emitter, (float) value, values.getRandomizedLifetime()));
        properties.percent(text("emitter.min_lifetime"), 1 - values.getRandomizedLifetime(), 0, 1, value ->
                changeLifetime(emitter, values.getLifetime(), (float) (1 - value)));
    }

    /**
     * The lifetime is stored twice: as properties for editors, and as a range the game picks from.
     */
    private void changeLifetime(ParticleEmitter emitter, float maximum, float randomShare) {
        EmitterProperties values = emitter.getProperties();
        PropertyGroupSet groups = emitter.getPropertyGroups();
        Lifetime before = new Lifetime(values.getLifetime(), values.getRandomizedLifetime(), groups.getLifetime());
        groups.setLifetimeRange(maximum, randomShare);
        Lifetime after = new Lifetime(maximum, randomShare, groups.getLifetime());
        history.change(List.of(emitter, "lifetime"), before, after, lifetime -> {
            values.setLifetime(lifetime.maximum());
            values.setRandomizedLifetime(lifetime.randomShare());
            groups.setLifetime(lifetime.group());
            reloadPreview();
        });
    }

    private void showAppearance(ParticleEmitter emitter, Fields fields) {
        EmitterProperties values = emitter.getProperties();
        properties.section(text("section.appearance"));
        properties.choice(text("emitter.blend"), choices("emitter.blend", BLEND_MODES),
                Math.floorMod(values.getShader(), BLEND_MODES), mode ->
                        history.change(null, values.getShader(), mode, values::setShader));
        fields.integer("emitter.texture_elements", 1, EmitterProperties::getNumTextureElements,
                EmitterProperties::setNumTextureElements);
        fields.percent("emitter.random_scale", EmitterProperties::getRandomizedScale,
                EmitterProperties::setRandomizedScale);
        Vector4f color = values.getRandomizedColor();
        properties.color(text("emitter.random_color"), new float[]{color.x(), color.y(), color.z(), color.w()},
                value -> history.change(List.of(emitter, "color"), values.getRandomizedColor(), new Vector4f(value),
                        values::setRandomizedColor));
        fields.check("emitter.random_gray", EmitterProperties::isRandomizedIsGrayscale,
                EmitterProperties::setRandomizedIsGrayscale, false);
        fields.check("emitter.random_rotation", EmitterProperties::isRandomizedRotationDirection,
                EmitterProperties::setRandomizedRotationDirection, true);
        if (values.isRandomizedRotationDirection()) {
            fields.percent("emitter.rotation_variance", EmitterProperties::getRandomizedRotation,
                    EmitterProperties::setRandomizedRotation);
        }
        fields.check("emitter.random_direction", properties -> properties.getRotationDirection() != 0,
                (properties, value) -> properties.setRotationDirection((byte) (value ? 1 : 0)), false);
        fields.check("emitter.tail", EmitterProperties::isHasTail, EmitterProperties::setHasTail, true);
        if (values.isHasTail()) {
            fields.number("emitter.tail_size", 1, EmitterProperties::getTailSize, EmitterProperties::setTailSize);
        }
        fields.check("emitter.world_oriented", EmitterProperties::isNotBillboarded,
                EmitterProperties::setNotBillboarded, false);
        fields.check("emitter.heat", EmitterProperties::isHeatParticle, EmitterProperties::setHeatParticle, false);
        fields.check("emitter.no_depth_test", EmitterProperties::isNoDepthTest, EmitterProperties::setNoDepthTest,
                false);
        fields.check("emitter.sort", EmitterProperties::isSortParticles, EmitterProperties::setSortParticles, false);
        fields.integer("emitter.extra_vertices", 0, EmitterProperties::getNumAdditionalVertices,
                EmitterProperties::setNumAdditionalVertices);
    }

    private void texture(String key, String value, Consumer<String> setter) {
        String[] current = {value};
        properties.text(text(key), value, name -> {
            history.change(null, current[0], name, changed -> {
                setter.accept(changed);
                reloadPreview();
            });
            current[0] = name;
        });
    }

    private List<String> choices(String key, int count) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < count; i++) result.add(text(key + "." + i));
        return result;
    }

    private void connection(String key, ParticleEmitter emitter, Function<EmitterConnections, Integer> getter,
                            BiConsumer<EmitterConnections, Integer> setter) {
        List<ParticleEmitter> emitters = getContent().getEmitters();
        List<String> names = new ArrayList<>();
        names.add(text("emitter.nothing"));
        for (int i = 0; i < emitters.size(); i++) names.add(i + ": " + emitters.get(i).getName());
        properties.choice(text(key), names, getter.apply(emitter.getConnections()) + 1, index ->
                rearrange(() -> setter.accept(emitter.getConnections(), index - 1), emitter));
    }

    // -- Property groups

    private void showGroup(ParticleEmitter emitter, String key, Function<PropertyGroupSet, PropertyGroup> getter,
                           BiConsumer<PropertyGroupSet, PropertyGroup> setter) {
        PropertyGroupSet groups = emitter.getPropertyGroups();
        PropertyGroup group = getter.apply(groups);
        // Old values must not change, so every edit makes a new group
        Consumer<PropertyGroup> change = value -> history.change(List.of(emitter, key), getter.apply(groups), value,
                changed -> setter.accept(groups, changed));

        List<String> types = new ArrayList<>();
        for (PropertyGroupType type : PropertyGroupType.values()) {
            types.add(text("group." + type.name().toLowerCase(Locale.ROOT)));
        }
        properties.choice(text("emitter." + key), types, group.getType().getId(), type -> {
            change.accept(defaultGroup(PropertyGroupType.fromId(type)));
            showProperties();
        });
        switch (group) {
            case ExactPropertyGroup exact -> properties.vector(text("group.value"), toArray(exact.getValue()), 1,
                    value -> change.accept(new ExactPropertyGroup(new Vector3f(value))));
            case BoxPropertyGroup box -> {
                properties.vector(text("group.min"), toArray(box.getMin()), 1, value -> change.accept(
                        new BoxPropertyGroup(new Vector3f(value), current(groups, getter, box).getMax())));
                properties.vector(text("group.max"), toArray(box.getMax()), 1, value -> change.accept(
                        new BoxPropertyGroup(current(groups, getter, box).getMin(), new Vector3f(value))));
            }
            case CubePropertyGroup cube -> properties.number(text("group.side"), cube.getSideLength(), 1,
                    value -> change.accept(new CubePropertyGroup((float) value)));
            case SpherePropertyGroup sphere -> {
                properties.number(text("group.radius"), sphere.getRadius(), 1, value -> change.accept(
                        new SpherePropertyGroup((float) value, current(groups, getter, sphere).isOnEdgeOnly())));
                properties.check(text("group.edge"), sphere.isOnEdgeOnly(), value -> change.accept(
                        new SpherePropertyGroup(current(groups, getter, sphere).getRadius(), value)));
            }
            case CylinderPropertyGroup cylinder -> {
                properties.number(text("group.radius"), cylinder.getRadius(), 1, value -> {
                    CylinderPropertyGroup now = current(groups, getter, cylinder);
                    change.accept(new CylinderPropertyGroup((float) value, now.getHeight(), now.isOnEdgeOnly()));
                });
                properties.number(text("group.height"), cylinder.getHeight(), 1, value -> {
                    CylinderPropertyGroup now = current(groups, getter, cylinder);
                    change.accept(new CylinderPropertyGroup(now.getRadius(), (float) value, now.isOnEdgeOnly()));
                });
                properties.check(text("group.edge"), cylinder.isOnEdgeOnly(), value -> {
                    CylinderPropertyGroup now = current(groups, getter, cylinder);
                    change.accept(new CylinderPropertyGroup(now.getRadius(), now.getHeight(), value));
                });
            }
            default -> {
            }
        }
    }

    /**
     * The group as it is now. The controls stay when a value changes, so theirs may be outdated.
     */
    @SuppressWarnings("unchecked")
    private static <G extends PropertyGroup> G current(PropertyGroupSet groups,
                                                       Function<PropertyGroupSet, PropertyGroup> getter, G shown) {
        PropertyGroup now = getter.apply(groups);
        return now.getClass() == shown.getClass() ? (G) now : shown;
    }

    private static PropertyGroup defaultGroup(PropertyGroupType type) {
        return switch (type) {
            case EXACT -> new ExactPropertyGroup(new Vector3f());
            case BOX -> new BoxPropertyGroup(new Vector3f(-10), new Vector3f(10));
            case CUBE -> new CubePropertyGroup(10);
            case SPHERE -> new SpherePropertyGroup(10, false);
            case CYLINDER -> new CylinderPropertyGroup(10, 10, false);
        };
    }

    private static float[] toArray(Vector3f vector) {
        return new float[]{vector.x(), vector.y(), vector.z()};
    }

    /**
     * Adds rows for the simple properties of an emitter. The key of a label is also the key of the edit.
     */
    private final class Fields {

        private final EmitterProperties values;

        private Fields(EmitterProperties values) {
            this.values = values;
        }

        private <V> void change(String key, Function<EmitterProperties, V> getter,
                                BiConsumer<EmitterProperties, V> setter, V value, boolean reload) {
            history.change(List.of(values, key), getter.apply(values), value, changed -> {
                setter.accept(values, changed);
                if (reload) reloadPreview();
            });
        }

        private void number(String key, double step, Function<EmitterProperties, Float> getter,
                            BiConsumer<EmitterProperties, Float> setter) {
            properties.number(text(key), getter.apply(values), step, value ->
                    change(key, getter, setter, (float) value, false));
        }

        /**
         * A number that is only read when an emitter starts. It cannot be negative.
         */
        private void spawnNumber(String key, double step, Function<EmitterProperties, Float> getter,
                                 BiConsumer<EmitterProperties, Float> setter) {
            properties.number(text(key), getter.apply(values), 0, Float.MAX_VALUE, step, value ->
                    change(key, getter, setter, (float) value, true));
        }

        private void percent(String key, Function<EmitterProperties, Float> getter,
                             BiConsumer<EmitterProperties, Float> setter) {
            properties.percent(text(key), getter.apply(values), -1000, 1000, value ->
                    change(key, getter, setter, (float) value, false));
        }

        private void integer(String key, int min, Function<EmitterProperties, Integer> getter,
                             BiConsumer<EmitterProperties, Integer> setter) {
            properties.integer(text(key), getter.apply(values), min, 1_000_000, value -> {
                change(key, getter, setter, value, true);
                tree.refresh();
            });
        }

        /**
         * @param refresh whether other rows depend on the value
         */
        private void check(String key, Function<EmitterProperties, Boolean> getter,
                           BiConsumer<EmitterProperties, Boolean> setter, boolean refresh) {
            properties.check(text(key), getter.apply(values), value -> {
                change(key, getter, setter, value, false);
                if (refresh) showProperties();
            });
        }

        private void choice(String key, int count, Function<EmitterProperties, Integer> getter,
                            BiConsumer<EmitterProperties, Integer> setter, boolean refresh) {
            properties.choice(text(key), choices(key, count), getter.apply(values), value -> {
                change(key, getter, setter, value, false);
                if (refresh) showProperties();
            });
        }
    }

    // ---------
    // Tracks --
    // ---------

    private void showTrack() {
        if (!(selectedElement() instanceof ParticleEmitter emitter)) return;
        Track<?> track = emitter.getTracks().all().get(shownTrack);
        List<CurveEditor.Point> points = new ArrayList<>();
        points.add(new CurveEditor.Point(0, track.getFirstKey().doubleValue()));
        for (Keyframe<?> key : track.getKeyframes()) {
            points.add(new CurveEditor.Point(key.getTime(), key.getValue().doubleValue()));
        }
        points.add(new CurveEditor.Point(1, track.getLastKey().doubleValue()));
        boolean isColor = shownTrack < COLOR_TRACKS;
        curve.setCurve(points, CurveEditor.InterpolationType.values()[track.getInterpolation().getId()],
                isColor ? 0 : -Float.MAX_VALUE, isColor ? 255 : Float.MAX_VALUE, isColor);
        updateGradient(emitter.getTracks());
    }

    private record TrackState(List<CurveEditor.Point> points, InterpolationType interpolation) {
    }

    private void onCurveEdited() {
        if (!(selectedElement() instanceof ParticleEmitter emitter)) return;
        Track<?> track = emitter.getTracks().all().get(shownTrack);
        boolean isColor = shownTrack < COLOR_TRACKS;
        TrackState before = stateOf(track);
        TrackState after = new TrackState(curve.getPoints(),
                InterpolationType.fromId(curve.getInterpolation().ordinal()));
        history.change(track, before, after, state -> {
            applyState(track, state, isColor);
            updateGradient(emitter.getTracks());
        });
    }

    private static TrackState stateOf(Track<?> track) {
        List<CurveEditor.Point> points = new ArrayList<>();
        points.add(new CurveEditor.Point(0, track.getFirstKey().doubleValue()));
        track.getKeyframes().forEach(key ->
                points.add(new CurveEditor.Point(key.getTime(), key.getValue().doubleValue())));
        points.add(new CurveEditor.Point(1, track.getLastKey().doubleValue()));
        return new TrackState(points, track.getInterpolation());
    }

    @SuppressWarnings("unchecked")
    private static void applyState(Track<?> track, TrackState state, boolean isColor) {
        Track<Number> target = (Track<Number>) track;
        Function<CurveEditor.Point, Number> valueOf = point -> isColor
                ? (Number) (int) Math.round(point.value()) : (Number) (float) point.value();
        List<CurveEditor.Point> points = state.points();
        target.setInterpolation(state.interpolation());
        target.setFirstKey(valueOf.apply(points.getFirst()));
        target.setLastKey(valueOf.apply(points.getLast()));
        target.getKeyframes().clear();
        for (CurveEditor.Point point : points.subList(1, points.size() - 1)) {
            target.addKeyframe(new Keyframe<>((float) point.time(), valueOf.apply(point)));
        }
    }

    /**
     * Shows the color a particle has over its life.
     */
    private void updateGradient(TrackSet tracks) {
        StringBuilder style = new StringBuilder("-fx-background-radius: 4; -fx-background-color: -color-base-dark, "
                + "linear-gradient(to right");
        for (int i = 0; i <= GRADIENT_STEPS; i++) {
            float time = (float) i / GRADIENT_STEPS;
            style.append(String.format(Locale.ROOT, ", rgba(%d, %d, %d, %.3f) %.1f%%",
                    tracks.getRed().evaluate(time), tracks.getGreen().evaluate(time), tracks.getBlue().evaluate(time),
                    tracks.getAlpha().evaluate(time) / 255.0, time * 100));
        }
        gradient.setStyle(style.append(");").toString());
    }
}
