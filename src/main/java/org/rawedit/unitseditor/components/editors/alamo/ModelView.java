package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.paint.Color;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.ModelPose;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.LightChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.ProxyChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.GLMesh;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.AlamoRenderer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shows a model in an {@link AlamoViewport}: in the pose it was made in or in one of an animation, with its bones and
 * the selected element.
 */
public class ModelView {

    private static final Color BONE = Color.rgb(230, 200, 90);
    private static final Color SELECTION = Color.rgb(255, 140, 40);
    private static final Color[] AXES = {Color.rgb(230, 80, 80), Color.rgb(90, 200, 90), Color.rgb(90, 130, 240)};

    private static final Pattern DETAIL_LEVEL = Pattern.compile("_LOD(\\d)");
    private static final Pattern DAMAGE_STATE = Pattern.compile("_ALT(\\d{1,8})");

    /**
     * What the graphics card holds of a sub-mesh.
     */
    private static final class Part {
        private final MeshChunk mesh;
        private final SubMeshChunk subMesh;
        private final GLMesh glMesh;

        private Part(MeshChunk mesh, SubMeshChunk subMesh, GLMesh glMesh) {
            this.mesh = mesh;
            this.subMesh = subMesh;
            this.glMesh = glMesh;
        }
    }

    private final AlamoViewport viewport;

    private AlamoObjectFile model;
    private ModelPose pose;
    private final List<Part> parts = new ArrayList<>();
    private boolean needsReload;

    /**
     * Meshes the user switched on or off in the view, regardless of what the file says.
     */
    private final Map<MeshChunk, Boolean> shownMeshes = new IdentityHashMap<>();
    private int detailLevel = 0;
    private int damageState = 0;
    private boolean showBones = false;
    private Object selection;
    private float modelSize = 100;

    public ModelView(AlamoViewport viewport) {
        this.viewport = viewport;
        viewport.setLinePainter(this::paintLines);
    }

    /**
     * Shows a model, null removes the current one.
     */
    public void show(AlamoObjectFile model) {
        this.model = model;
        this.pose = model != null ? new ModelPose(model) : null;
        this.shownMeshes.clear();
        this.selection = null;
        // Like the game does up close and undamaged: the highest number is the finest one
        this.detailLevel = getDetailLevels().isEmpty() ? 0 : getDetailLevels().getLast();
        this.damageState = getDamageStates().isEmpty() ? 0 : getDamageStates().getFirst();
        reload();
        if (model != null) frameModel();
    }

    /**
     * Loads the model into the renderer again before the next frame. Needed after a shader or a texture was changed.
     */
    public void reload() {
        needsReload = true;
    }

    /**
     * Takes over changed bones, or bones that were added.
     */
    public void updateSkeleton() {
        pose = new ModelPose(model);
        // The renderer needs the new pose of the file for skinned meshes
        needsReload = true;
    }

    /**
     * Goes back to the pose the model was made in.
     */
    public void resetPose() {
        if (pose == null) return;
        pose.reset();
    }

    /**
     * Takes the pose of an animation, see {@link ModelPose#apply}.
     */
    public void applyPose(AlamoAnimation animation, int[] bones, float frame) {
        if (pose == null) return;
        pose.apply(animation, bones, frame);
    }

    /**
     * Call this before every frame, while OpenGL can be used.
     */
    public void update() {
        AlamoRenderer renderer = viewport.getRenderer();
        if (renderer == null || model == null) return;
        if (needsReload) {
            needsReload = false;
            viewport.showMessage(null);
            load(renderer);
        }
        renderer.setPose(bone -> bone < pose.getBoneCount() ? pose.getWorldTransform(bone) : null);
        for (Part part : parts) {
            part.glMesh.setVisible(isMeshShown(part.mesh));
        }
    }

    /**
     * Gives the renderer a copy of the model in which every material is a visible mesh with a name of its own. Hidden
     * meshes can be switched on that way, and the name tells which part a mesh of the renderer is.
     */
    private void load(AlamoRenderer renderer) {
        AlamoObjectFile copy = new AlamoObjectFile();
        copy.setBones(model.getBones());
        Map<String, Part> partsByName = new HashMap<>();
        for (MeshChunk mesh : model.getMeshChunks()) {
            for (SubMeshChunk subMesh : mesh.getMeshes()) {
                if (subMesh.getVertexCount() == 0 || subMesh.getTriangleCount() == 0) continue;
                String name = "#" + partsByName.size();
                MeshChunk part = new MeshChunk();
                part.setName(name);
                part.setVisible(true);
                part.setConstraintBoneIndex(mesh.getConstraintBoneIndex());
                part.addSubMesh(subMesh);
                copy.addMesh(part);
                partsByName.put(name, new Part(mesh, subMesh, null));
            }
        }
        renderer.loadModel(copy, Instance.project != null ? Instance.project.data() : null);

        parts.clear();
        for (GLMesh glMesh : renderer.getMeshes()) {
            Part part = partsByName.get(glMesh.getName());
            if (part == null) continue;
            parts.add(new Part(part.mesh, part.subMesh, glMesh));
            part.subMesh.releaseViews();
        }
    }

    // -------------
    // Visibility --
    // -------------

    /**
     * Whether a mesh is shown in the view. Without a decision of the user it is as in the game, which picks one of the
     * detail levels and damage states and uses shadow volumes only to compute shadows.
     */
    public boolean isMeshShown(MeshChunk mesh) {
        Boolean shown = shownMeshes.get(mesh);
        if (shown != null) return shown;
        if (pose == null || !pose.isMeshVisible(mesh) || isShadowVolume(mesh)) return false;
        int detail = detailLevelOf(mesh);
        int damage = damageStateOf(mesh);
        return (detail < 0 || detail == detailLevel) && (damage < 0 || damage == damageState);
    }

    private static boolean isShadowVolume(MeshChunk mesh) {
        return !mesh.getMeshes().isEmpty() && mesh.getMeshes().stream().allMatch(subMesh ->
                subMesh.getMaterialInfo().getShaderName().toLowerCase(Locale.ROOT).contains("shadowvolume"));
    }

    /**
     * The game takes a single digit after "_LOD", and pays attention to the case.
     *
     * @return -1 if the mesh belongs to all levels
     */
    private static int detailLevelOf(MeshChunk mesh) {
        return numberIn(mesh.getName(), DETAIL_LEVEL);
    }

    private static int damageStateOf(MeshChunk mesh) {
        return numberIn(mesh.getName(), DAMAGE_STATE);
    }

    private static int numberIn(String name, Pattern pattern) {
        Matcher matcher = pattern.matcher(name);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    /**
     * The detail levels the model has, sorted.
     */
    public List<Integer> getDetailLevels() {
        return numbersOf(ModelView::detailLevelOf);
    }

    /**
     * The damage states the model has, sorted.
     */
    public List<Integer> getDamageStates() {
        return numbersOf(ModelView::damageStateOf);
    }

    private List<Integer> numbersOf(ToIntFunction<MeshChunk> numberOf) {
        if (model == null) return List.of();
        return model.getMeshChunks().stream().mapToInt(numberOf).filter(number -> number >= 0).distinct().sorted()
                .boxed().toList();
    }

    public int getDetailLevel() {
        return detailLevel;
    }

    /**
     * Shows the meshes of a detail level. Meshes that were switched on or off go back to what the game does.
     */
    public void setDetailLevel(int detailLevel) {
        this.detailLevel = detailLevel;
        shownMeshes.clear();
    }

    public int getDamageState() {
        return damageState;
    }

    /**
     * Shows the meshes of a damage state, see {@link #setDetailLevel}.
     */
    public void setDamageState(int damageState) {
        this.damageState = damageState;
        shownMeshes.clear();
    }

    public void setMeshShown(MeshChunk mesh, boolean shown) {
        shownMeshes.put(mesh, shown);
    }

    public void resetShownMesh(MeshChunk mesh) {
        shownMeshes.remove(mesh);
    }

    public void setShowBones(boolean showBones) {
        this.showBones = showBones;
    }

    /**
     * Marks a mesh, bone, light or proxy in the view.
     */
    public void setSelection(Object selection) {
        this.selection = selection;
    }

    // --------
    // Lines --
    // --------

    private void paintLines(LineBatch batch) {
        if (model == null || pose == null) return;
        if (showBones) {
            for (int i = 0; i < pose.getBoneCount(); i++) {
                int parent = model.getBones().get(i).getParentIndex();
                // Everything hangs on the root, lines to it would only be in the way
                if (parent <= 0 || parent >= pose.getBoneCount()) {
                    paintCross(batch, i, modelSize * 0.008f, BONE);
                    continue;
                }
                OverlayRenderer.line(batch, positionOf(parent), positionOf(i), BONE);
                paintCross(batch, i, modelSize * 0.008f, BONE);
            }
        }
        switch (selection) {
            case MeshChunk mesh -> paintBounds(batch, mesh);
            case Bone bone -> paintAxes(batch, model.getBones().indexOf(bone));
            case LightChunk light -> paintAxes(batch, light.getConstraintBoneIndex());
            case ProxyChunk proxy -> paintAxes(batch, proxy.getBoneIndex());
            case null, default -> {
            }
        }
    }

    private Vector3f positionOf(int bone) {
        return pose.getWorldTransform(bone).getTranslation(new Vector3f());
    }

    private void paintCross(LineBatch batch, int bone, float size, Color color) {
        Vector3f center = positionOf(bone);
        for (int axis = 0; axis < 3; axis++) {
            Vector3f offset = new Vector3f().setComponent(axis, size);
            OverlayRenderer.line(batch, new Vector3f(center).sub(offset), new Vector3f(center).add(offset), color);
        }
    }

    private void paintAxes(LineBatch batch, int bone) {
        if (bone < 0 || bone >= pose.getBoneCount()) return;
        paintCross(batch, bone, modelSize * 0.015f, SELECTION);
        Vector3f center = positionOf(bone);
        for (int axis = 0; axis < 3; axis++) {
            Vector3f direction = pose.getWorldTransform(bone)
                    .transformDirection(new Vector3f().setComponent(axis, 1));
            if (direction.lengthSquared() == 0) continue;
            direction.normalize(modelSize * 0.08f);
            OverlayRenderer.line(batch, center, direction.add(center), AXES[axis]);
        }
    }

    private void paintBounds(LineBatch batch, MeshChunk mesh) {
        Vector3f[] corners = cornersOf(mesh);
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) == 0) OverlayRenderer.line(batch, corners[i], corners[i | bit], SELECTION);
            }
        }
    }

    private Vector3f[] cornersOf(MeshChunk mesh) {
        float[] min = mesh.getBoundsMin();
        float[] max = mesh.getBoundsMax();
        boolean skinned = mesh.getMeshes().stream().anyMatch(SubMeshChunk::isSkinned);
        int bone = mesh.getConstraintBoneIndex();
        Matrix4f matrix = !skinned && bone >= 0 && bone < pose.getBoneCount()
                ? pose.getWorldTransform(bone) : new Matrix4f();
        Vector3f[] corners = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = matrix.transformPosition(new Vector3f((i & 1) == 0 ? min[0] : max[0],
                    (i & 2) == 0 ? min[1] : max[1], (i & 4) == 0 ? min[2] : max[2]));
        }
        return corners;
    }

    /**
     * Places the camera so that all visible meshes can be seen.
     */
    private void frameModel() {
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);
        boolean anyVisible = model.getMeshChunks().stream().anyMatch(this::isMeshShown);
        for (MeshChunk mesh : model.getMeshChunks()) {
            if (anyVisible && !isMeshShown(mesh)) continue;
            for (Vector3f corner : cornersOf(mesh)) {
                min.min(corner);
                max.max(corner);
            }
        }
        for (int i = 0; model.getMeshChunks().isEmpty() && i < pose.getBoneCount(); i++) {
            min.min(positionOf(i));
            max.max(positionOf(i));
        }
        if (min.x() > max.x()) return;
        Vector3f center = new Vector3f(min).add(max).mul(0.5f);
        float radius = Math.max(1, min.distance(max) / 2);
        modelSize = radius * 2;
        viewport.frame(center, radius);
    }
}
