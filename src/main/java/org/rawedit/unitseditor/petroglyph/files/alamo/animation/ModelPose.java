package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;

import java.nio.ByteBuffer;

/**
 * Where the bones of a model are at a moment, and which of them are shown. Without an animation it is the pose the model
 * was made in.
 */
public class ModelPose {

    /**
     * Vertices of a hidden bone shrink to a point. Exactly 0 would leave no normals.
     */
    private static final float HIDDEN_SCALE = 1.0e-4f;

    private final AlamoObjectFile model;
    private final Matrix4f[] world;
    private final Matrix4f[] bind;
    private final Matrix4f[] inverseBind;
    private final boolean[] visible;
    private final boolean[] animatedVisibility;

    public ModelPose(AlamoObjectFile model) {
        this.model = model;
        int count = model.getBones().size();
        this.world = new Matrix4f[count];
        this.bind = new Matrix4f[count];
        this.inverseBind = new Matrix4f[count];
        this.visible = new boolean[count];
        this.animatedVisibility = new boolean[count];
        updateSkeleton();
    }

    /**
     * Takes over the bones of the model again after they were edited, and resets the pose.
     */
    public void updateSkeleton() {
        for (int i = 0; i < world.length; i++) {
            bind[i] = model.getBones().get(i).getWorldTransform();
            inverseBind[i] = bind[i].invert(new Matrix4f());
        }
        reset();
    }

    /**
     * Goes back to the pose the model was made in.
     */
    public void reset() {
        for (int i = 0; i < world.length; i++) {
            world[i] = new Matrix4f(bind[i]);
            visible[i] = model.getBones().get(i).isVisible();
            animatedVisibility[i] = false;
        }
    }

    /**
     * Takes the pose of an animation.
     *
     * @param bones the bone of each track, see {@link AlamoAnimation#resolveBones}
     * @param frame time in frames, values between two frames are blended
     */
    public void apply(AlamoAnimation animation, int[] bones, float frame) {
        Matrix4f[] local = new Matrix4f[world.length];
        for (int i = 0; i < local.length; i++) {
            Bone bone = model.getBones().get(i);
            local[i] = bone.getLocalTransform();
            visible[i] = bone.isVisible();
            animatedVisibility[i] = false;
        }
        for (int i = 0; i < bones.length; i++) {
            if (bones[i] < 0 || bones[i] >= local.length) continue;
            AnimationTrack track = animation.getTracks().get(i);
            local[bones[i]] = track.sample(frame, animation.getFrameCount());
            if (track.getVisibility().isPresent()) {
                visible[bones[i]] = track.getVisibility().get((int) frame);
                animatedVisibility[bones[i]] = true;
            }
        }
        for (int i = 0; i < local.length; i++) {
            // A parent always comes before its children
            int parent = model.getBones().get(i).getParentIndex();
            world[i] = parent >= 0 && parent < i ? new Matrix4f(world[parent]).mul(local[i]) : local[i];
        }
    }

    public int getBoneCount() {
        return world.length;
    }

    /**
     * The transform of a bone relative to the model.
     */
    public Matrix4f getWorldTransform(int bone) {
        return world[bone];
    }

    public boolean isBoneVisible(int bone) {
        return visible[bone];
    }

    /**
     * Whether a mesh is shown. An animation that shows and hides the bone of a mesh overrules the mesh's own flag.
     */
    public boolean isMeshVisible(MeshChunk mesh) {
        int bone = mesh.getConstraintBoneIndex();
        if (bone >= 0 && bone < visible.length && animatedVisibility[bone]) return visible[bone];
        return mesh.isVisible();
    }

    /**
     * Computes the vertices of a sub-mesh in model space.
     *
     * @param positions receives three numbers per vertex
     * @param normals   receives three numbers per vertex
     */
    public void transform(MeshChunk mesh, SubMeshChunk subMesh, float[] positions, float[] normals) {
        ByteBuffer data = subMesh.getVertexData();
        int stride = subMesh.getStride();
        if (subMesh.isSkinned()) {
            Matrix4f[] palette = new Matrix4f[world.length];
            Matrix3f[] normalPalette = new Matrix3f[world.length];
            for (int i = 0; i < world.length; i++) {
                palette[i] = new Matrix4f(world[i]).mul(inverseBind[i]);
                if (animatedVisibility[i] && !visible[i]) {
                    palette[i] = new Matrix4f(world[i]).scale(HIDDEN_SCALE).mul(inverseBind[i]);
                }
                normalPalette[i] = palette[i].normal(new Matrix3f());
            }
            Matrix4f identity = new Matrix4f();
            Matrix3f normalIdentity = new Matrix3f();
            for (int i = 0; i < subMesh.getVertexCount(); i++) {
                int bone = subMesh.getVertexBone(i);
                boolean known = bone >= 0 && bone < world.length;
                transformVertex(data, i * stride, i * 3, known ? palette[bone] : identity,
                        known ? normalPalette[bone] : normalIdentity, positions, normals);
            }
            return;
        }
        int bone = mesh.getConstraintBoneIndex();
        Matrix4f matrix = bone >= 0 && bone < world.length ? world[bone] : new Matrix4f();
        Matrix3f normalMatrix = matrix.normal(new Matrix3f());
        for (int i = 0; i < subMesh.getVertexCount(); i++) {
            transformVertex(data, i * stride, i * 3, matrix, normalMatrix, positions, normals);
        }
    }

    private static void transformVertex(ByteBuffer data, int source, int target, Matrix4f matrix,
                                        Matrix3f normalMatrix, float[] positions, float[] normals) {
        Vector3f vector = new Vector3f(data.getFloat(source), data.getFloat(source + 4), data.getFloat(source + 8));
        matrix.transformPosition(vector);
        positions[target] = vector.x;
        positions[target + 1] = vector.y;
        positions[target + 2] = vector.z;

        int normal = source + SubMeshChunk.OFFSET_NORMAL;
        vector.set(data.getFloat(normal), data.getFloat(normal + 4), data.getFloat(normal + 8));
        normalMatrix.transform(vector);
        if (vector.lengthSquared() > 0) vector.normalize();
        normals[target] = vector.x;
        normals[target + 1] = vector.y;
        normals[target + 2] = vector.z;
    }
}
