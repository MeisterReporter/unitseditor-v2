package org.rawedit.unitseditor.components.editors;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.joml.Vector3f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.alamo.AlamoEditor;
import org.rawedit.unitseditor.components.editors.alamo.AlamoFiles;
import org.rawedit.unitseditor.components.editors.alamo.CommitField;
import org.rawedit.unitseditor.components.editors.alamo.EditorButtons;
import org.rawedit.unitseditor.components.editors.alamo.ModelView;
import org.rawedit.unitseditor.components.editors.alamo.NumberField;
import org.rawedit.unitseditor.components.editors.alamo.PlaybackBar;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationFiles;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.LightChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialParameter;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.ProxyChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoWriter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Shows and edits Alamo models (.alo): names and flags of the meshes, their materials, bones, lights and proxies. The
 * geometry itself stays as it is. The animations of the model can be played.
 */
public class AlamoObjectViewer extends AlamoEditor<AlamoObjectFile> {

    public static final String ROOT = "ROOT";

    private static final Logger log = Logger.getClientInstance();

    /**
     * Elements of the tree that hold others. All other elements are the parts of the model themselves.
     */
    private enum Group {
        MODEL, MESHES, SKELETON, LIGHTS, PROXIES, ANIMATIONS, REST_POSE
    }

    /**
     * Up to this many materials are shown opened.
     */
    private static final int OPEN_MATERIALS = 2;

    private final ModelView view = new ModelView(viewport);
    private final TreeView<Object> tree = new TreeView<>();
    private final Map<Object, TreeItem<Object>> treeItems = new IdentityHashMap<>();
    private final Button removeButton;
    private final PlaybackBar playback = new PlaybackBar(bundle);

    private volatile List<AnimationFiles.Entry> animations = List.of();
    private AlamoAnimation animation;
    private AnimationFiles.Entry animationEntry;
    private int[] animationBones;

    public AlamoObjectViewer() {
        tree.setShowRoot(true);
        tree.setCellFactory(ignored -> new ElementCell());
        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> onSelected());

        removeButton = EditorButtons.button("delete", text("model.remove_proxy"), this::removeProxy);
        setElements(text("model.elements"), tree,
                EditorButtons.button("bone", text("model.add_bone"), this::addBone),
                EditorButtons.button("add", text("model.add_proxy"), this::addProxy),
                removeButton);

        viewport.addToggle("bone", text("view.bones"), false, view::setShowBones);
        viewport.setOnFrame(seconds -> {
            playback.advance(seconds);
            view.update();
        });

        playback.setOnFrameChanged(this::applyAnimation);
        showPlayback(false);
        viewBox.getChildren().add(playback);
    }

    // ----------
    // Loading --
    // ----------

    @Override
    protected AlamoObjectFile parse(File file, byte[] bytes) throws IOException {
        AlamoObjectFile model = new AlamoParser().parseModel(bytes);
        animations = AnimationFiles.findAnimations(file, AlamoFiles.getResourceProvider());
        return model;
    }

    @Override
    protected byte[] write(AlamoObjectFile model) {
        return AlamoWriter.writeModel(model);
    }

    @Override
    protected void onLoaded(AlamoObjectFile model) {
        view.show(model);
        buildTree();
        tree.getSelectionModel().select(tree.getRoot());
    }

    @Override
    protected void onReverted() {
        // Bones and proxies may have come or gone
        buildTree();
        view.updateSkeleton();
        view.reload();
        applyAnimation();
        showProperties();
    }

    // -------
    // Tree --
    // -------

    private void buildTree() {
        AlamoObjectFile model = getContent();
        Object selected = selectedElement();
        Map<Object, Boolean> expanded = new IdentityHashMap<>();
        treeItems.forEach((element, item) -> expanded.put(element, item.isExpanded()));
        treeItems.clear();

        TreeItem<Object> root = createItem(Group.MODEL);
        root.setExpanded(true);
        addGroup(root, Group.MESHES, model.getMeshChunks());
        TreeItem<Object> skeleton = createItem(Group.SKELETON);
        root.getChildren().add(skeleton);
        for (Bone bone : model.getBones()) {
            // A parent always comes before its children
            Bone parent = model.getBone(bone.getParentIndex());
            TreeItem<Object> item = createItem(bone);
            treeItems.getOrDefault(parent, skeleton).getChildren().add(item);
        }
        addGroup(root, Group.LIGHTS, model.getLights());
        addGroup(root, Group.PROXIES, model.getProxies());
        if (!animations.isEmpty()) {
            List<Object> entries = new ArrayList<>();
            entries.add(Group.REST_POSE);
            entries.addAll(animations);
            addGroup(root, Group.ANIMATIONS, entries);
        }

        if (expanded.isEmpty()) {
            // Some models only have a skeleton
            if (treeItems.containsKey(Group.MESHES)) treeItems.get(Group.MESHES).setExpanded(true);
            // The root bone has nothing to say
            if (!model.getBones().isEmpty()) treeItems.get(model.getBones().getFirst()).setExpanded(true);
        }
        expanded.forEach((element, value) -> {
            if (treeItems.containsKey(element)) treeItems.get(element).setExpanded(value);
        });
        tree.setRoot(root);
        select(treeItems.containsKey(selected) ? selected : Group.MODEL);
    }

    private TreeItem<Object> createItem(Object element) {
        TreeItem<Object> item = new TreeItem<>(element);
        treeItems.put(element, item);
        return item;
    }

    private void addGroup(TreeItem<Object> root, Group group, List<?> elements) {
        if (elements.isEmpty()) return;
        TreeItem<Object> item = createItem(group);
        for (Object element : elements) item.getChildren().add(createItem(element));
        root.getChildren().add(item);
    }

    private Object selectedElement() {
        TreeItem<Object> item = tree.getSelectionModel().getSelectedItem();
        return item != null ? item.getValue() : null;
    }

    private void select(Object element) {
        TreeItem<Object> item = treeItems.get(element);
        if (item == null) return;
        for (TreeItem<Object> parent = item.getParent(); parent != null; parent = parent.getParent()) {
            parent.setExpanded(true);
        }
        tree.getSelectionModel().select(item);
        tree.scrollTo(Math.max(0, tree.getRow(item) - 3));
    }

    private String labelOf(Object element) {
        AlamoObjectFile model = getContent();
        if (model == null) return "";
        return switch (element) {
            case Group group -> switch (group) {
                case MODEL -> getCurrentFile().getName();
                case MESHES -> text("model.meshes").formatted(model.getMeshChunks().size());
                case SKELETON -> text("model.skeleton").formatted(model.getBones().size());
                case LIGHTS -> text("model.lights").formatted(model.getLights().size());
                case PROXIES -> text("model.proxies").formatted(model.getProxies().size());
                case ANIMATIONS -> text("model.animations").formatted(animations.size());
                case REST_POSE -> text("model.rest_pose");
            };
            case MeshChunk mesh -> mesh.getName();
            case Bone bone -> bone.getName();
            case LightChunk light -> light.getName();
            case ProxyChunk proxy -> proxy.getName();
            default -> element.toString();
        };
    }

    /**
     * An element of the tree. Meshes have a box that shows or hides them in the view.
     */
    private final class ElementCell extends TreeCell<Object> {

        private final CheckBox shown = new CheckBox();

        private ElementCell() {
            shown.setFocusTraversable(false);
            shown.setOnAction(event -> {
                if (getItem() instanceof MeshChunk mesh) view.setMeshShown(mesh, shown.isSelected());
            });
        }

        @Override
        protected void updateItem(Object element, boolean empty) {
            super.updateItem(element, empty);
            if (empty || element == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            setText(labelOf(element));
            if (element instanceof MeshChunk mesh) {
                shown.setSelected(view.isMeshShown(mesh));
                setGraphic(shown);
            } else {
                setGraphic(null);
            }
        }
    }

    private void onSelected() {
        Object element = selectedElement();
        removeButton.setDisable(!(element instanceof ProxyChunk));
        view.setSelection(element);
        if (element == Group.REST_POSE) {
            stopAnimation();
        } else if (element instanceof AnimationFiles.Entry entry && entry != animationEntry) {
            loadAnimation(entry);
        }
        showProperties();
    }

    // -------------
    // Properties --
    // -------------

    private void showProperties() {
        if (getContent() == null) return;
        Object element = selectedElement();
        properties.show(element, () -> showProperties(element));
    }

    private void showProperties(Object element) {
        switch (element) {
            case MeshChunk mesh -> showMesh(mesh);
            case Bone bone -> showBone(bone);
            case LightChunk light -> showLight(light);
            case ProxyChunk proxy -> showProxy(proxy);
            case AnimationFiles.Entry entry -> showAnimation(entry);
            case null, default -> showModel();
        }
    }

    /**
     * Makes an edit that changes a label of the tree.
     */
    private void rename(Object element, String oldName, String newName, Consumer<String> setter) {
        history.change(List.of(element, "name"), oldName, newName, name -> {
            setter.accept(name);
            tree.refresh();
        });
    }

    private void showModel() {
        AlamoObjectFile model = getContent();
        properties.section(text("section.overview"));
        properties.info(text("info.vertices"), "%,d".formatted(model.getVertexCount()));
        properties.info(text("info.triangles"), "%,d".formatted(model.getTriangleCount()));
        properties.info(text("info.meshes"), Integer.toString(model.getMeshChunks().size()));
        properties.info(text("info.bones"), Integer.toString(model.getBones().size()));
        properties.info(text("info.lights"), Integer.toString(model.getLights().size()));
        properties.info(text("info.proxies"), Integer.toString(model.getProxies().size()));

        if (view.getDetailLevels().size() > 1 || view.getDamageStates().size() > 1) {
            properties.section(text("section.view"));
            levelChoice("view.detail_level", view.getDetailLevels(), view.getDetailLevel(), view::setDetailLevel);
            levelChoice("view.damage_state", view.getDamageStates(), view.getDamageState(), view::setDamageState);
        }

        TreeSet<String> shaders = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        TreeSet<String> textures = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (MeshChunk mesh : model.getMeshChunks()) {
            for (SubMeshChunk subMesh : mesh.getMeshes()) {
                shaders.add(subMesh.getMaterialInfo().getShaderName());
                for (MaterialParameter parameter : subMesh.getMaterialInfo().getParameters()) {
                    if (parameter.getType() == MaterialParameter.Type.TEXTURE) {
                        textures.add((String) parameter.getValue());
                    }
                }
            }
        }
        showNames(text("section.textures"), textures);
        showNames(text("section.shaders"), shaders);
    }

    private void levelChoice(String key, List<Integer> levels, int selected, IntConsumer onChange) {
        if (levels.size() < 2) return;
        properties.choice(text(key), levels.stream().map(String::valueOf).toList(), levels.indexOf(selected), index -> {
            onChange.accept(levels.get(index));
            tree.refresh();
        });
    }

    private void showNames(String title, TreeSet<String> names) {
        if (names.isEmpty()) return;
        properties.section(title);
        names.forEach(name -> properties.wide(new Label(name)));
    }

    // -- Mesh

    private void showMesh(MeshChunk mesh) {
        properties.section(text("section.mesh"));
        properties.text(text("field.name"), mesh.getName(), name -> rename(mesh, mesh.getName(), name, mesh::setName));
        properties.check(text("mesh.visible"), mesh.isVisible(), value ->
                history.change(null, mesh.isVisible(), value, visible -> {
                    mesh.setVisible(visible);
                    view.resetShownMesh(mesh);
                    tree.refresh();
                }));
        properties.check(text("mesh.collision"), mesh.hasCollision(), value ->
                history.change(null, mesh.hasCollision(), value, mesh::setCollision));
        boneChoice(mesh.getConstraintBoneIndex(), bone ->
                history.change(null, mesh.getConstraintBoneIndex(), bone, index -> {
                    mesh.setConstraintBoneIndex(index);
                    view.reload();
                }));
        properties.info(text("info.vertices"), "%,d".formatted(mesh.getVertexCount()));
        properties.info(text("info.triangles"), "%,d".formatted(mesh.getTriangleCount()));
        properties.info(text("info.size"), "%s x %s x %s".formatted(sizeOf(mesh, 0), sizeOf(mesh, 1), sizeOf(mesh, 2)));

        int count = mesh.getMeshes().size();
        for (int i = 0; i < count; i++) {
            String title = count == 1 ? text("section.material") : text("section.material_number").formatted(i + 1);
            properties.section(title, i < OPEN_MATERIALS);
            showMaterial(mesh.getMeshes().get(i));
        }
    }

    private static String sizeOf(MeshChunk mesh, int axis) {
        float size = mesh.getBoundsMax()[axis] - mesh.getBoundsMin()[axis];
        return NumberField.format(Math.round(size * 10) / 10.0, false);
    }

    private void showMaterial(SubMeshChunk subMesh) {
        MaterialInfo material = subMesh.getMaterialInfo();
        ComboBox<String> shader = new ComboBox<>();
        shader.getItems().addAll(MaterialInfo.ShaderList);
        if (Arrays.stream(MaterialInfo.ShaderList).noneMatch(material.getShaderName()::equals)) {
            shader.getItems().addFirst(material.getShaderName());
        }
        shader.getSelectionModel().select(material.getShaderName());
        shader.setMaxWidth(Double.MAX_VALUE);
        shader.setOnAction(event -> history.change(null, material.getShaderName(), shader.getValue(), name -> {
            material.setShaderName(name);
            view.reload();
        }));
        properties.row(text("material.shader"), shader);

        for (MaterialParameter parameter : material.getParameters()) {
            showParameter(material, parameter);
        }
        properties.info(text("info.vertex_format"), subMesh.getVertexFormat());
        showNewParameter(material);
    }

    private void showParameter(MaterialInfo material, MaterialParameter parameter) {
        Consumer<Object> change = value -> history.change(List.of(parameter, "value"), parameter.getValue(), value,
                changed -> {
                    material.setParameterValue(parameter, changed);
                    if (parameter.getType() == MaterialParameter.Type.TEXTURE) view.reload();
                });
        Button remove = EditorButtons.button("close", text("material.remove_parameter"), () -> {
            int index = material.getParameters().indexOf(parameter);
            history.perform(null, () -> {
                material.removeParameter(parameter);
                view.reload();
            }, () -> {
                material.addParameter(index, parameter);
                view.reload();
            });
            showProperties();
        });

        String name = parameter.getName();
        switch (parameter.getType()) {
            case INT -> properties.row(name, withButton(new NumberField((int) parameter.getValue(), true,
                    Integer.MIN_VALUE, Integer.MAX_VALUE, 1, value -> change.accept((int) value)), remove));
            case FLOAT -> properties.row(name, withButton(new NumberField((float) parameter.getValue(), false,
                    -Float.MAX_VALUE, Float.MAX_VALUE, 0.1, value -> change.accept((float) value)), remove));
            case TEXTURE -> properties.row(name, withButton(new CommitField((String) parameter.getValue(),
                    change::accept), remove));
            case FLOAT3, FLOAT4 -> {
                float[] value = (float[]) parameter.getValue();
                if (isColor(name)) {
                    properties.color(name, value, change::accept, remove);
                } else {
                    properties.vector(name, value, 0.1, change::accept, remove);
                }
            }
        }
    }

    private static HBox withButton(CommitField field, Button button) {
        HBox.setHgrow(field, Priority.ALWAYS);
        return new HBox(4, field, button);
    }

    private static boolean isColor(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("color") || lower.contains("diffuse") || lower.contains("specular")
                || lower.contains("emissive") || lower.contains("colorization");
    }

    /**
     * Adds a row to add a parameter, which a shader may need that the material had no use for before.
     */
    private void showNewParameter(MaterialInfo material) {
        CommitField name = new CommitField("", value -> {
        });
        name.setPromptText(text("material.new_parameter"));
        HBox.setHgrow(name, Priority.ALWAYS);
        ComboBox<MaterialParameter.Type> type = new ComboBox<>();
        type.getItems().addAll(MaterialParameter.Type.values());
        type.getSelectionModel().select(MaterialParameter.Type.TEXTURE);
        Button add = EditorButtons.button("add", text("material.add_parameter"), () -> {
            String text = name.getText().trim();
            if (text.isEmpty() || material.getParameter(text) != null) return;
            MaterialParameter parameter = new MaterialParameter(null, text, type.getValue(),
                    type.getValue().defaultValue());
            history.perform(null, () -> {
                material.addParameter(parameter);
                view.reload();
            }, () -> {
                material.removeParameter(parameter);
                view.reload();
            });
            showProperties();
        });
        properties.wide(new HBox(4, name, type, add));
    }

    // -- Bone

    private void showBone(Bone bone) {
        AlamoObjectFile model = getContent();
        properties.section(text("section.bone"));
        properties.text(text("field.name"), bone.getName(), name -> rename(bone, bone.getName(), name, bone::setName));
        properties.info(text("bone.index"), Integer.toString(model.getBones().indexOf(bone)));
        Bone parent = model.getBone(bone.getParentIndex());
        properties.info(text("bone.parent"), parent != null ? parent.getName() : "-");
        properties.check(text("bone.visible"), bone.isVisible(), value ->
                history.change(null, bone.isVisible(), value, visible -> {
                    bone.setVisible(visible);
                    updateBones();
                }));
        properties.choice(text("bone.billboard"), Arrays.stream(Bone.Billboard.values())
                        .map(mode -> text("bone.billboard." + mode.name().toLowerCase(Locale.ROOT))).toList(),
                bone.getBillboard(), mode -> history.change(null, bone.getBillboard(), mode, bone::setBillboard));

        // The root is the model itself, the game expects it to stay where it is
        if (parent == null) return;
        properties.section(text("section.transform"));
        properties.hint(text("bone.transform_hint"));
        float[] matrix = bone.getMatrix();
        properties.vector(text("bone.position"), new float[]{matrix[3], matrix[7], matrix[11]}, 0.5, position -> {
            // The rest of the matrix stays exactly as it is
            float[] changed = bone.getMatrix().clone();
            for (int i = 0; i < 3; i++) changed[i * 4 + 3] = position[i];
            changeMatrix(bone, changed);
        });
        properties.vector(text("bone.rotation"), toArray(bone.getRotation()), 5, rotation ->
                changeMatrix(bone, Bone.matrixOf(translationOf(bone), new Vector3f(rotation), bone.getScale())));
        properties.vector(text("bone.scale"), toArray(bone.getScale()), 0.1, scale ->
                changeMatrix(bone, Bone.matrixOf(translationOf(bone), bone.getRotation(), new Vector3f(scale))));
    }

    private void changeMatrix(Bone bone, float[] matrix) {
        history.change(List.of(bone, "matrix"), bone.getMatrix(), matrix, changed -> {
            bone.setMatrix(changed);
            updateBones();
        });
    }

    private static Vector3f translationOf(Bone bone) {
        return new Vector3f(bone.getMatrix()[3], bone.getMatrix()[7], bone.getMatrix()[11]);
    }

    private static float[] toArray(Vector3f vector) {
        return new float[]{vector.x(), vector.y(), vector.z()};
    }

    private void updateBones() {
        view.updateSkeleton();
        applyAnimation();
    }

    /**
     * Adds a bone to the selected one, to attach something there. It comes last, so all others keep their index.
     */
    private void addBone() {
        AlamoObjectFile model = getContent();
        if (model == null || model.getBones().isEmpty()) return;
        int parent = selectedElement() instanceof Bone selected ? model.getBones().indexOf(selected) : 0;
        Bone bone = new Bone(text("model.new_bone"), model);
        bone.setParentIndex(parent);
        history.perform(null, () -> model.getBones().add(bone), () -> model.getBones().remove(bone));
        updateBones();
        buildTree();
        select(bone);
    }

    // -- Light

    private void showLight(LightChunk light) {
        properties.section(text("section.light"));
        properties.text(text("field.name"), light.getName(), name -> rename(light, light.getName(), name,
                light::setName));
        properties.choice(text("light.type"), List.of(text("light.type.omni"), text("light.type.directional"),
                text("light.type.spot")), light.getType(), type ->
                history.change(null, light.getType(), type, light::setType));
        boneChoice(light.getConstraintBoneIndex(), bone ->
                history.change(null, light.getConstraintBoneIndex(), bone, light::setConstraintBoneIndex));
        properties.color(text("light.color"), light.getColor(), color ->
                history.change(List.of(light, "color"), light.getColor(), color, light::setColor));
        lightNumber(light, "light.intensity", light.getIntensity(), light::setIntensity);
        lightNumber(light, "light.attenuation_start", light.getFarAttenuationStart(), light::setFarAttenuationStart);
        lightNumber(light, "light.attenuation_end", light.getFarAttenuationEnd(), light::setFarAttenuationEnd);
        lightNumber(light, "light.hotspot", light.getHotspotSize(), light::setHotspotSize);
        lightNumber(light, "light.falloff", light.getFalloffSize(), light::setFalloffSize);
    }

    private void lightNumber(LightChunk light, String key, float value, Consumer<Float> setter) {
        float[] current = {value};
        properties.number(text(key), value, 0.1, number -> {
            history.change(List.of(light, key), current[0], (float) number, setter);
            current[0] = (float) number;
        });
    }

    // -- Proxy

    private void showProxy(ProxyChunk proxy) {
        properties.section(text("section.proxy"));
        properties.text(text("proxy.file"), proxy.getName(), name -> rename(proxy, proxy.getName(), name,
                proxy::setName));
        boneChoice(proxy.getBoneIndex(), bone ->
                history.change(null, proxy.getBoneIndex(), bone, proxy::setBoneIndex));
        properties.check(text("proxy.hidden"), proxy.isHidden(), value ->
                history.change(null, proxy.isHidden(), value, proxy::setHidden));
        properties.check(text("proxy.alt_stay_hidden"), proxy.isAltDecreaseStayHidden(), value ->
                history.change(null, proxy.isAltDecreaseStayHidden(), value, proxy::setAltDecreaseStayHidden));
        properties.hint(text("proxy.hint"));
    }

    private void addProxy() {
        AlamoObjectFile model = getContent();
        if (model == null || model.getBones().isEmpty()) return;
        int bone = selectedElement() instanceof Bone selected ? model.getBones().indexOf(selected) : 0;
        ProxyChunk proxy = new ProxyChunk(null, "p_new", bone);
        history.perform(null, () -> model.getProxies().add(proxy), () -> model.getProxies().remove(proxy));
        buildTree();
        select(proxy);
    }

    private void removeProxy() {
        AlamoObjectFile model = getContent();
        if (model == null || !(selectedElement() instanceof ProxyChunk proxy)) return;
        int index = model.getProxies().indexOf(proxy);
        history.perform(null, () -> model.getProxies().remove(proxy), () -> model.getProxies().add(index, proxy));
        buildTree();
    }

    /**
     * Adds a row to choose the bone something hangs on.
     */
    private void boneChoice(int selected, IntConsumer onChange) {
        List<Bone> bones = getContent().getBones();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < bones.size(); i++) names.add(i + ": " + bones.get(i).getName());
        properties.choice(text("field.bone"), names, selected, onChange);
    }

    // -------------
    // Animations --
    // -------------

    private void loadAnimation(AnimationFiles.Entry entry) {
        stopAnimation();
        animationEntry = entry;
        Thread thread = new Thread(() -> {
            AlamoAnimation parsed = null;
            try {
                byte[] bytes = entry.file() != null ? Files.readAllBytes(entry.file().toPath())
                        : AlamoFiles.getResourceProvider().read(entry.path());
                if (bytes == null) throw new IOException("Cannot read " + entry.path());
                parsed = AlamoAnimationParser.parse(bytes);
            } catch (IOException | RuntimeException e) {
                log.error(e);
            }
            AlamoAnimation result = parsed;
            Platform.runLater(() -> {
                // Something else may have been selected in the meantime
                if (isDisposed() || animationEntry != entry) return;
                if (result == null) {
                    animationEntry = null;
                    showError(text("animation.failed").formatted(entry.label()));
                    return;
                }
                animation = result;
                animationBones = result.resolveBones(getContent());
                showPlayback(true);
                playback.setAnimation(result.getFrameCount(), result.getFramesPerSecond());
                playback.setPlaying(true);
                showProperties();
            });
        }, "Alamo animation loader");
        thread.setDaemon(true);
        thread.start();
    }

    private void applyAnimation() {
        if (animation != null) {
            view.applyPose(animation, animationBones, (float) playback.getFrame());
        }
    }

    private void stopAnimation() {
        animation = null;
        animationEntry = null;
        playback.setPlaying(false);
        showPlayback(false);
        view.resetPose();
    }

    private void showPlayback(boolean visible) {
        playback.setVisible(visible);
        playback.setManaged(visible);
    }

    private void showAnimation(AnimationFiles.Entry entry) {
        if (animation == null) return;
        properties.section(text("section.animation"));
        properties.info(text("field.name"), entry.label());
        properties.info(text("animation.frames"), Integer.toString(animation.getFrameCount()));
        properties.info(text("animation.rate"), NumberField.format(animation.getFramesPerSecond(), false));
        properties.info(text("animation.duration"), "%.2f s".formatted(animation.getDuration()));
        properties.info(text("animation.tracks"), Integer.toString(animation.getTracks().size()));
        if (entry.file() != null) {
            Button open = new Button(text("animation.open"));
            open.setOnAction(event -> Instance.openEditor(entry.file(), null));
            properties.wide(open);
        }
    }

    @Override
    public void dispose() {
        playback.setPlaying(false);
        animation = null;
        view.show(null);
        super.dispose();
    }
}
