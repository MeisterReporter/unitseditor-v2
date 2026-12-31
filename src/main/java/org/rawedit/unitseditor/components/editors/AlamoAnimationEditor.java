package org.rawedit.unitseditor.components.editors;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.FileChooser;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.components.editors.alamo.AlamoEditor;
import org.rawedit.unitseditor.components.editors.alamo.AlamoFiles;
import org.rawedit.unitseditor.components.editors.alamo.EditorButtons;
import org.rawedit.unitseditor.components.editors.alamo.ModelView;
import org.rawedit.unitseditor.components.editors.alamo.NumberField;
import org.rawedit.unitseditor.components.editors.alamo.PlaybackBar;
import org.rawedit.unitseditor.components.editors.alamo.TrackGraph;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationChannel;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationFiles;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.FrameBits;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

/**
 * Plays and edits Alamo animations (.ala). The animation is shown on the model it belongs to by its name, or on one the
 * user chooses. The list shows what is animated, one track per bone; the properties show its values at the current frame.
 */
public class AlamoAnimationEditor extends AlamoEditor<AlamoAnimation> {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Which frames an edit changes.
     */
    private enum Scope {
        FRAME, AROUND, ALL
    }

    private static final int TRANSLATION = 0;
    private static final int ROTATION = 1;
    private static final int SCALE = 2;
    private static final String[] CHANNELS = {"translation", "rotation", "scale"};

    private final ModelView view = new ModelView(viewport);
    private final PlaybackBar playback = new PlaybackBar(bundle);
    private final TrackGraph translationGraph = new TrackGraph(this::goToFrame);
    private final TrackGraph rotationGraph = new TrackGraph(this::goToFrame);
    private final HBox graphs = new HBox(translationGraph, rotationGraph);

    /**
     * The animation itself, followed by its tracks.
     */
    private final ListView<Object> list = new ListView<>();
    private boolean onlyAnimated = false;

    /**
     * The model of the animation, or null if there is none.
     */
    private volatile AlamoObjectFile model;
    private volatile String modelName;
    private int[] bones = new int[0];

    private Scope scope = Scope.FRAME;
    private int scopeRadius = 5;
    /**
     * Shows the values of the current frame in the controls.
     */
    private Runnable frameUpdater = () -> {
    };

    public AlamoAnimationEditor() {
        list.getStyleClass().add("no-contrast");
        list.setCellFactory(ignored -> new TrackCell());
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, element) -> onSelected());
        ToggleButton filter = EditorButtons.toggle("filter_list", text("animation.only_animated"), false, value -> {
            onlyAnimated = value;
            fillList();
        });
        setElements(text("animation.elements"), list, filter);

        viewport.addToggle("bone", text("view.bones"), true, view::setShowBones);
        view.setShowBones(true);
        viewport.setOnFrame(seconds -> {
            playback.advance(seconds);
            view.update();
        });
        playback.setOnFrameChanged(this::onFrameChanged);

        HBox.setHgrow(translationGraph, Priority.ALWAYS);
        HBox.setHgrow(rotationGraph, Priority.ALWAYS);
        translationGraph.setPrefWidth(300);
        rotationGraph.setPrefWidth(300);
        graphs.setPadding(new Insets(0, 4, 4, 4));
        viewBox.getChildren().addAll(playback, graphs);
    }

    // ----------
    // Loading --
    // ----------

    @Override
    protected AlamoAnimation parse(File file, byte[] bytes) throws IOException {
        AlamoAnimation animation = AlamoAnimationParser.parse(bytes);
        findModel(file);
        return animation;
    }

    /**
     * Looks for the model next to the animation first, then in the files of the game.
     */
    private void findModel(File file) {
        model = null;
        modelName = null;
        try {
            File modelFile = AnimationFiles.findModelFile(file);
            if (modelFile != null) {
                model = new AlamoParser().parseModel(Files.readAllBytes(modelFile.toPath()));
                modelName = modelFile.getName();
                return;
            }
            String path = AnimationFiles.findModelPath(file, AlamoFiles.getResourceProvider());
            byte[] bytes = path != null ? AlamoFiles.getResourceProvider().read(path) : null;
            if (bytes != null) {
                model = new AlamoParser().parseModel(bytes);
                modelName = path.substring(path.lastIndexOf('/') + 1);
            }
        } catch (IOException | RuntimeException e) {
            // The animation can still be edited
            log.error(e);
        }
    }

    @Override
    protected byte[] write(AlamoAnimation animation) {
        return AlamoAnimationWriter.write(animation);
    }

    @Override
    protected void onLoaded(AlamoAnimation animation) {
        playback.setAnimation(animation.getFrameCount(), animation.getFramesPerSecond());
        showModel();
        fillList();
        list.getSelectionModel().selectFirst();
        playback.setPlaying(true);
    }

    private void showModel() {
        viewport.showMessage(model == null ? text("animation.no_model") : null);
        view.show(model);
        updateBones();
    }

    private void updateBones() {
        bones = model != null ? getContent().resolveBones(model) : new int[0];
        applyPose();
        list.refresh();
    }

    private void chooseModel() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(text("animation.choose_model"));
        chooser.setInitialDirectory(getCurrentFile().getAbsoluteFile().getParentFile());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Alamo", "*.alo", "*.ALO"));
        File file = chooser.showOpenDialog(getScene().getWindow());
        if (file == null) return;
        try {
            model = new AlamoParser().parseModel(Files.readAllBytes(file.toPath()));
            modelName = file.getName();
        } catch (IOException | RuntimeException e) {
            log.error(e);
            showError(text("load.failed").formatted(file.getName(), e.getMessage()));
            return;
        }
        showModel();
        onSelected();
    }

    @Override
    protected void onReverted() {
        playback.setFramesPerSecond(getContent().getFramesPerSecond());
        updateBones();
        showProperties();
        showGraphs();
    }

    // -------
    // List --
    // -------

    private void fillList() {
        AlamoAnimation animation = getContent();
        if (animation == null) return;
        Object selected = list.getSelectionModel().getSelectedItem();
        List<Object> elements = new ArrayList<>();
        elements.add(animation);
        for (AnimationTrack track : animation.getTracks()) {
            if (!onlyAnimated || track.isAnimated()) elements.add(track);
        }
        list.getItems().setAll(elements);
        list.getSelectionModel().select(elements.contains(selected) ? selected : animation);
    }

    /**
     * A track. Those that do not change over time, or have no bone in the model, are dimmed.
     */
    private final class TrackCell extends ListCell<Object> {
        @Override
        protected void updateItem(Object element, boolean empty) {
            super.updateItem(element, empty);
            setOpacity(1);
            if (empty || element == null || getContent() == null) {
                setText(null);
            } else if (element instanceof AnimationTrack track) {
                boolean missing = model != null && boneOf(track) < 0;
                setText(missing ? text("animation.missing_bone").formatted(track.getBoneName())
                        : track.getBoneName());
                setOpacity(missing || !track.isAnimated() ? 0.55 : 1);
            } else {
                setText(getCurrentFile().getName());
            }
        }
    }

    private int boneOf(AnimationTrack track) {
        int index = getContent().getTracks().indexOf(track);
        return index >= 0 && index < bones.length ? bones[index] : -1;
    }

    private AnimationTrack selectedTrack() {
        return list.getSelectionModel().getSelectedItem() instanceof AnimationTrack track ? track : null;
    }

    private void onSelected() {
        if (getContent() == null) return;
        AnimationTrack track = selectedTrack();
        int bone = track != null ? boneOf(track) : -1;
        view.setSelection(bone >= 0 ? model.getBone(bone) : null);
        graphs.setVisible(track != null);
        graphs.setManaged(track != null);
        showProperties();
        showGraphs();
    }

    // -----------
    // Playback --
    // -----------

    private void goToFrame(int frame) {
        playback.setPlaying(false);
        playback.setFrame(frame);
    }

    private void onFrameChanged() {
        if (getContent() == null) return;
        applyPose();
        translationGraph.setFrame(playback.getFrame());
        rotationGraph.setFrame(playback.getFrame());
        frameUpdater.run();
    }

    private void applyPose() {
        if (model != null && getContent() != null) {
            view.applyPose(getContent(), bones, (float) playback.getFrame());
        }
    }

    private int currentFrame() {
        return (int) playback.getFrame();
    }

    private void showGraphs() {
        AnimationTrack track = selectedTrack();
        if (track == null) return;
        int frames = getContent().getFrameCount();
        translationGraph.setValues(text("animation.translation"),
                rowsOf(track.getTranslation(), frame -> track.getTranslation().get(frame), false), frames);
        rotationGraph.setValues(text("animation.rotation"),
                rowsOf(track.getRotation(), frame -> anglesOf(track.getRotation().get(frame)), true), frames);
    }

    /**
     * @param angles whether the numbers are degrees, which may jump from 180 to -180 without anything moving
     */
    private float[][] rowsOf(AnimationChannel channel, IntFunction<float[]> valueOf, boolean angles) {
        int count = channel.isAnimated() ? getContent().getFrameCount() : 1;
        float[][] rows = new float[3][count];
        for (int frame = 0; frame < count; frame++) {
            float[] value = valueOf.apply(frame);
            for (int i = 0; i < 3; i++) {
                float number = value[i];
                if (angles && frame > 0) {
                    number += 360 * Math.round((rows[i][frame - 1] - number) / 360);
                }
                rows[i][frame] = number;
            }
        }
        return rows;
    }

    // -------------
    // Properties --
    // -------------

    private void showProperties() {
        if (getContent() == null) return;
        Object element = list.getSelectionModel().getSelectedItem();
        frameUpdater = () -> {
        };
        properties.show(element, () -> {
            if (element instanceof AnimationTrack track) {
                showTrack(track);
            } else {
                showAnimation(getContent());
            }
        });
    }

    private void showAnimation(AlamoAnimation animation) {
        properties.section(text("section.animation"));
        properties.info(text("animation.frames"), Integer.toString(animation.getFrameCount()));
        properties.number(text("animation.rate"), animation.getFramesPerSecond(), 0.1, 1000, 1, value ->
                history.change(List.of(animation, "rate"), animation.getFramesPerSecond(), (float) value, rate -> {
                    animation.setFramesPerSecond(rate);
                    playback.setFramesPerSecond(rate);
                }));
        properties.info(text("animation.duration"), "%.2f s".formatted(animation.getDuration()));
        properties.info(text("animation.tracks"), Integer.toString(animation.getTracks().size()));
        properties.info(text("animation.layout"),
                text(animation.isSharedLayout() ? "animation.layout.foc" : "animation.layout.eaw"));
        properties.hint(text("animation.loop_hint"));

        properties.section(text("section.model"));
        properties.info(text("animation.model"), modelName != null ? modelName : "-");
        Button choose = new Button(text("animation.choose_model"));
        choose.setOnAction(event -> chooseModel());
        properties.wide(choose);
    }

    private void showTrack(AnimationTrack track) {
        AlamoAnimation animation = getContent();
        properties.section(text("section.track"));
        properties.text(text("animation.bone"), track.getBoneName(), name ->
                history.change(null, track.getBoneName(), name, value -> {
                    track.setBoneName(value);
                    updateBones();
                }));

        properties.section(text("section.frame"));
        List<String> scopes = List.of(text("animation.scope.frame"), text("animation.scope.around"),
                text("animation.scope.all"));
        properties.choice(text("animation.scope"), scopes, scope.ordinal(), index -> {
            scope = Scope.values()[index];
            showProperties();
        });
        if (scope == Scope.AROUND) {
            properties.integer(text("animation.scope.radius"), scopeRadius, 1, 1000, value -> scopeRadius = value);
        }

        int frame = currentFrame();
        NumberField[] translation = properties.vector(text("animation.translation"),
                track.getTranslation().get(frame), 0.5, value -> changeTranslation(track, value));
        NumberField[] rotation = properties.vector(text("animation.rotation"),
                anglesOf(track.getRotation().get(frame)), 5, value -> changeRotation(track, value));
        CheckBox visible = properties.check(text("animation.visible"), track.getVisibility().get(frame), value ->
                changeBits(track.getVisibility(), value));
        // The layout of Forces of Corruption has no place for step keys
        CheckBox step = animation.isSharedLayout() ? null
                : properties.check(text("animation.step"), track.getStepKeys().get(frame), value ->
                changeBits(track.getStepKeys(), value));

        frameUpdater = () -> {
            int current = currentFrame();
            showVector(translation, track.getTranslation().get(current));
            showVector(rotation, anglesOf(track.getRotation().get(current)));
            visible.setSelected(track.getVisibility().get(current));
            if (step != null) step.setSelected(track.getStepKeys().get(current));
        };

        properties.section(text("section.channels"), false);
        properties.hint(text("animation.channels_hint"));
        animatedCheck(track, TRANSLATION);
        animatedCheck(track, ROTATION);
        animatedCheck(track, SCALE);
        if (track.getVisibility().isPresent()) {
            Button clear = new Button(text("animation.clear_visibility"));
            clear.setOnAction(event -> {
                changeBits(track.getVisibility(), FrameBits::clear);
                showProperties();
            });
            properties.wide(clear);
        }
    }

    private static void showVector(NumberField[] fields, float[] value) {
        for (int i = 0; i < fields.length; i++) {
            if (!fields[i].isEdited()) fields[i].showValue(value[i]);
        }
    }

    private void animatedCheck(AnimationTrack track, int kind) {
        AnimationChannel channel = switch (kind) {
            case TRANSLATION -> track.getTranslation();
            case ROTATION -> track.getRotation();
            default -> track.getScale();
        };
        properties.check(text("animation.animate_" + CHANNELS[kind]), channel.isAnimated(), value -> {
            changeChannel(null, channel, changed -> {
                changed.setAnimated(value);
                return changed;
            });
            list.refresh();
        });
    }

    // ----------
    // Editing --
    // ----------

    /**
     * How much of an edit of the current frame another frame takes over, from 0 to 1.
     */
    private float weightOf(int frame, int edited) {
        return switch (scope) {
            case ALL -> 1;
            case FRAME -> frame == edited ? 1 : 0;
            case AROUND -> {
                float t = Math.max(0, 1 - Math.abs(frame - edited) / (scopeRadius + 1.0f));
                yield t * t * (3 - 2 * t);
            }
        };
    }

    private void changeTranslation(AnimationTrack track, float[] value) {
        int edited = stopAtFrame();
        AnimationChannel channel = track.getTranslation();
        changeChannel(List.of(track, "translation", edited), channel, changed -> {
            Vector3f delta = new Vector3f(value).sub(new Vector3f(channel.get(edited)));
            for (int frame = 0; frame < framesOf(changed); frame++) {
                float weight = changed.isAnimated() ? weightOf(frame, edited) : 1;
                if (weight == 0) continue;
                // The frame itself gets exactly what was typed in
                Vector3f moved = new Vector3f(changed.get(frame)).add(new Vector3f(delta).mul(weight));
                changed.set(frame, frame == edited ? value : new float[]{moved.x(), moved.y(), moved.z()});
            }
            return changed;
        });
    }

    private void changeRotation(AnimationTrack track, float[] degrees) {
        int edited = stopAtFrame();
        AnimationChannel channel = track.getRotation();
        Quaternionf target = quaternionOf(degrees);
        changeChannel(List.of(track, "rotation", edited), channel, changed -> {
            Quaternionf delta = new Quaternionf(target).mul(toQuaternion(channel.get(edited)).conjugate());
            for (int frame = 0; frame < framesOf(changed); frame++) {
                float weight = changed.isAnimated() ? weightOf(frame, edited) : 1;
                if (weight == 0) continue;
                Quaternionf old = toQuaternion(changed.get(frame));
                Quaternionf turned = new Quaternionf().slerp(delta, weight).mul(old).normalize();
                // Both signs are the same rotation, but the next frame is blended with this one
                if (turned.dot(old) < 0) turned.mul(-1);
                changed.set(frame, turned.x(), turned.y(), turned.z(), turned.w());
            }
            return changed;
        });
    }

    private int framesOf(AnimationChannel channel) {
        return channel.isAnimated() ? getContent().getFrameCount() : 1;
    }

    /**
     * An edit belongs to a whole frame, so the animation stops there.
     */
    private int stopAtFrame() {
        int frame = currentFrame();
        if (playback.isPlaying()) goToFrame(frame);
        return frame;
    }

    private void changeChannel(Object key, AnimationChannel channel, UnaryOperator<AnimationChannel> edit) {
        AnimationChannel before = channel.copy();
        AnimationChannel after = edit.apply(channel.copy());
        history.change(key, before, after, value -> {
            channel.restore(value);
            applyPose();
            showGraphs();
        });
    }

    private void changeBits(FrameBits bits, boolean value) {
        int edited = stopAtFrame();
        int frameCount = getContent().getFrameCount();
        changeBits(bits, changed -> {
            for (int frame = 0; frame < frameCount; frame++) {
                boolean inRange = scope == Scope.AROUND ? Math.abs(frame - edited) <= scopeRadius
                        : weightOf(frame, edited) > 0;
                if (inRange) changed.set(frame, value, frameCount);
            }
        });
    }

    private void changeBits(FrameBits bits, Consumer<FrameBits> edit) {
        FrameBits before = bits.copy();
        FrameBits after = bits.copy();
        edit.accept(after);
        history.perform(null, () -> {
            bits.restore(after);
            applyPose();
            list.refresh();
        }, () -> {
            bits.restore(before);
            applyPose();
            list.refresh();
        });
    }

    // ------------
    // Rotations --
    // ------------

    private static Quaternionf toQuaternion(float[] value) {
        return new Quaternionf(value[0], value[1], value[2], value[3]);
    }

    /**
     * Degrees around X, Y and Z in the same order as {@link Bone#getRotation()}.
     */
    private static float[] anglesOf(float[] quaternion) {
        Vector3f angles = new Matrix3f().rotation(toQuaternion(quaternion).normalize())
                .getEulerAnglesZYX(new Vector3f());
        float[] degrees = {angles.x(), angles.y(), angles.z()};
        for (int i = 0; i < 3; i++) {
            // More digits than this are only noise of the conversion
            degrees[i] = Math.round(Math.toDegrees(degrees[i]) * 1000) / 1000.0f;
        }
        return degrees;
    }

    private static Quaternionf quaternionOf(float[] degrees) {
        return new Quaternionf().rotateZYX((float) Math.toRadians(degrees[2]), (float) Math.toRadians(degrees[1]),
                (float) Math.toRadians(degrees[0]));
    }

    @Override
    public void dispose() {
        playback.setPlaying(false);
        view.show(null);
        model = null;
        super.dispose();
    }
}
