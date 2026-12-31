package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Material;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.RenderStates;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.SceneFrame;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEngineParameter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OpenGL model composed of multiple GLMesh instances.
 * <p>
 * Provides helpers to build a GLModel from an AlamoObjectFile and to render and clean up all associated meshes.
 */
public class GLModel {

    private record Draw(GLMesh mesh, Matrix4f world, float distance) {
    }

    /** Both are case-sensitive in the game, and only one digit counts for the detail. */
    private static final Pattern LOD = Pattern.compile("_LOD(\\d)");
    private static final Pattern ALT = Pattern.compile("_ALT(\\d{1,6})");

    private final AlamoObjectFile file;
    private final List<GLMesh> meshes = new ArrayList<>();
    private final Matrix4f[] bind;
    private final Matrix4f[] inverseBind;
    private IntFunction<Matrix4f> pose;
    private String name;

    private GLModel(AlamoObjectFile file) {
        this.file = file;
        bind = AloToGLConverter.getBoneTransforms(file);
        inverseBind = new Matrix4f[bind.length];
        for (int i = 0; i < bind.length; i++) {
            inverseBind[i] = bind[i].invertAffine(new Matrix4f());
        }
    }

    /**
     * Loads a GLModel from a parsed ALO file. This converts source geometry into GLMeshData and then creates
     * GPU-resident GLMesh objects. Shaders and textures follow in the background.
     *
     * @param aloFile parsed ALO file
     *
     * @return constructed GLModel
     */
    public static GLModel loadFromAlo(AlamoObjectFile aloFile) {
        GLModel model = new GLModel(aloFile);
        AloToGLConverter.convertModel(aloFile, meshData -> model.meshes.add(new GLMesh(meshData)));
        model.hideVariants(0);
        return model;
    }

    /**
     * Shows the variants of the meshes the game would show close to the camera: those with the highest number after
     * {@code _LOD} and those with the given number after {@code _ALT}. Meshes without these suffixes stay as they are.
     *
     * @param damage number of the state of damage, 0 for undamaged
     */
    private void hideVariants(int damage) {
        int detail = meshes.stream().mapToInt(mesh -> suffixNumber(LOD, mesh.getName())).max().orElse(-1);
        for (GLMesh mesh : meshes) {
            int lod = suffixNumber(LOD, mesh.getName());
            int alt = suffixNumber(ALT, mesh.getName());
            if (lod >= 0 && lod != detail || alt >= 0 && alt != damage) {
                mesh.setVisible(false);
            }
        }
    }

    private static int suffixNumber(Pattern pattern, String name) {
        Matcher matcher = pattern.matcher(name);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
    }

    /**
     * Moves the bones.
     *
     * @param pose returns the transform of a bone relative to the model, {@code null} for the pose of the file
     */
    public void setPose(IntFunction<Matrix4f> pose) {
        this.pose = pose;
    }

    private Matrix4f boneTransform(int bone) {
        if (bone < 0 || bone >= bind.length) {
            return new Matrix4f();
        }
        Matrix4f posed = pose == null ? null : pose.apply(bone);
        return posed != null ? posed : bind[bone];
    }

    /**
     * Renders all visible meshes: solid ones first, then the transparent ones from back to front.
     */
    public void render(SceneFrame frame) {
        List<Draw> opaque = new ArrayList<>();
        List<Draw> transparent = new ArrayList<>();
        for (GLMesh mesh : meshes) {
            if (!mesh.isVisible() || !mesh.getMaterial().prepare()) {
                continue;
            }
            Material.Phase phase = mesh.getMaterial().getPhase();
            if (phase != Material.Phase.OPAQUE && phase != Material.Phase.TRANSPARENT) {
                continue;
            }
            Matrix4f world = worldOf(mesh, frame);
            float distance = world.transformPosition(new Vector3f(mesh.getCenter())).distance(frame.getEye());
            (phase == Material.Phase.OPAQUE ? opaque : transparent).add(new Draw(mesh, world, distance));
        }
        transparent.sort((a, b) -> Float.compare(b.distance, a.distance));

        for (List<Draw> draws : List.of(opaque, transparent)) {
            for (Draw draw : draws) {
                frame.setObject(draw.world);
                if (draw.mesh.isSkinned()) {
                    frame.getEngine().set(FxEngineParameter.SKINMATRIXARRAY, paletteOf(draw.mesh));
                }
                draw.mesh.render(frame, draw.world);
            }
        }
        RenderStates.reset();
    }

    private Matrix4f worldOf(GLMesh mesh, SceneFrame frame) {
        if (mesh.isSkinned()) {
            // Such vertices are in the space of the model already
            return new Matrix4f();
        }
        int bone = mesh.getBoneIndex();
        Matrix4f world = new Matrix4f(boneTransform(bone));
        int billboard = bone >= 0 && bone < file.getBones().size() ? file.getBones().get(bone).getBillboard() : 0;
        return billboard == 0 ? world : Billboards.turn(world, billboard, bindOffset(bone), frame);
    }

    /** Distance of a bone from its parent. */
    private Vector3f bindOffset(int bone) {
        return AloToGLConverter.convertBoneMatrix(file.getBones().get(bone)).getTranslation(new Vector3f());
    }

    /** The matrices a skinning effect moves the vertices with: from the pose of the file to the current one. */
    private float[] paletteOf(GLMesh mesh) {
        float[] palette = new float[AloToGLConverter.MAX_SKIN_BONES * 12];
        int[] mapping = mesh.getBoneMapping();
        float[] elements = new float[16];
        for (int i = 0; i < AloToGLConverter.MAX_SKIN_BONES; i++) {
            int bone = i < mapping.length ? mapping[i] : -1;
            Matrix4f matrix = bone < 0 || bone >= bind.length ? new Matrix4f()
                    : new Matrix4f(boneTransform(bone)).mul(inverseBind[bone]);
            matrix.get(elements);
            // Three of four columns of each row
            for (int row = 0; row < 4; row++) {
                System.arraycopy(elements, row * 4, palette, i * 12 + row * 3, 3);
            }
        }
        return palette;
    }

    /**
     * Returns the sphere around the visible meshes in the pose of the file: centre and radius, or {@code null} if
     * nothing is visible.
     */
    public float[] getBounds() {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (GLMesh mesh : meshes) {
            if (!mesh.isVisible() || mesh.getTriangleCount() == 0) {
                continue;
            }
            int bone = mesh.isSkinned() ? -1 : mesh.getBoneIndex();
            Matrix4f world = bone >= 0 && bone < bind.length ? bind[bone] : new Matrix4f();
            Vector3f center = world.transformPosition(new Vector3f(mesh.getCenter()));
            Vector3f scale = world.getScale(new Vector3f());
            float radius = mesh.getRadius() * Math.max(scale.x, Math.max(scale.y, scale.z));
            min.min(new Vector3f(center).sub(radius, radius, radius));
            max.max(new Vector3f(center).add(radius, radius, radius));
        }
        if (min.x > max.x) {
            return null;
        }
        Vector3f center = new Vector3f(min).add(max).mul(0.5f);
        float size = Math.max(max.x - min.x, Math.max(max.y - min.y, max.z - min.z));
        return new float[]{center.x, center.y, center.z, size * 0.5f};
    }

    /**
     * Releases GPU resources for all meshes in the model.
     */
    public void cleanup() {
        for (GLMesh mesh : meshes) {
            mesh.cleanup();
        }
        meshes.clear();
    }

    public List<GLMesh> getMeshes() {
        return meshes;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
