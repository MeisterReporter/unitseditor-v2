package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Converts parsed ALO models to structures suitable for OpenGL upload.
 * <p>
 * Nothing is transformed here. The effects of the game expect vertices in the space of the file, and the transforms of
 * the bones become the world matrix of a draw.
 */
public class AloToGLConverter {

    static final int OFFSET_POSITION = 0;
    static final int OFFSET_NORMAL = 12;
    static final int OFFSET_TEX_COORD = 24;
    static final int OFFSET_TANGENT = 56;
    static final int OFFSET_BINORMAL = 68;
    static final int OFFSET_COLOR = 80;
    /** Distance of the bone numbers from the end of a vertex; the layouts differ in front of them. */
    static final int BONE_FROM_END = 32;

    /** Bones a skinning effect knows ({@code m_skinMatrixArray}). */
    static final int MAX_SKIN_BONES = 24;

    /**
     * Converts a full ALO model, one entry per sub-mesh, hidden ones included. They are passed on one by one, because
     * large models would need a lot of memory at once.
     *
     * @param aloFile parsed AlamoObjectFile instance
     * @param target  receives the data ready for GPU upload; it is released when the call returns
     */
    public static void convertModel(AlamoObjectFile aloFile, Consumer<GLMeshData> target) {
        for (MeshChunk meshChunk : aloFile.getMeshChunks()) {
            for (SubMeshChunk subMesh : meshChunk.getMeshes()) {
                GLMeshData glMesh = convertSubMesh(subMesh);
                try {
                    glMesh.setName(meshChunk.getName());
                    glMesh.setVisible(meshChunk.isVisible() && subMesh.isVisible());
                    glMesh.setBoneIndex(meshChunk.getConstraintBoneIndex());
                    target.accept(glMesh);
                } finally {
                    glMesh.release();
                }
            }
        }
    }

    /**
     * Computes the transforms of all bones including their parents, in the pose the model was made in.
     *
     * @param aloFile source file containing bone definitions
     *
     * @return one transform per bone, from its space to that of the model
     */
    public static Matrix4f[] getBoneTransforms(AlamoObjectFile aloFile) {
        List<Bone> bones = aloFile.getBones();
        Matrix4f[] result = new Matrix4f[bones.size()];
        for (int i = 0; i < result.length; i++) {
            Matrix4f local = convertBoneMatrix(bones.get(i));
            int parent = bones.get(i).getParentIndex();
            // Parents are stored before their children
            result[i] = parent >= 0 && parent < i ? new Matrix4f(result[parent]).mul(local) : local;
        }
        return result;
    }

    /**
     * Converts the transform of a bone, relative to its parent.
     *
     * @param bone source bone containing a double[4][4] matrix, translation in the last column
     */
    public static Matrix4f convertBoneMatrix(Bone bone) {
        double[][] m = bone.getRotationMatrix();
        Matrix4f result = new Matrix4f();
        if (m == null || m.length < 3) {
            return result;
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 4; column++) {
                result.setRowColumn(row, column, (float) m[row][column]);
            }
        }
        // Setting elements does not tell JOML that the matrix is no longer the identity
        return result.determineProperties();
    }

    private static GLMeshData convertSubMesh(SubMeshChunk subMesh) {
        ByteBuffer source = subMesh.getVertexData();
        int stride = subMesh.getStride();
        int count = subMesh.getVertexCount();
        String format = subMesh.getVertexFormat() == null ? "" : subMesh.getVertexFormat().toLowerCase(Locale.ROOT);
        boolean skinned = subMesh.getBoneMapping().length > 0;

        ByteBuffer vertices = MemoryUtil.memAlloc(count * stride).order(ByteOrder.LITTLE_ENDIAN);
        vertices.put(0, source, 0, count * stride);

        if (format.equals("ald3dvertrskinnu2") || format.equals("ald3dvertrskinnu2c")
                || format.equals("ald3dvertgrass")) {
            // The engine packs these coordinates into 16 bit integers, and the effects scale them back
            for (int i = 0; i < count; i++) {
                int offset = i * stride + OFFSET_TEX_COORD;
                vertices.putFloat(offset, vertices.getFloat(offset) * 4096f);
                vertices.putFloat(offset + 4, vertices.getFloat(offset + 4) * 4096f);
            }
        }

        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        float[] skinNormals = skinned ? new float[count * 4] : null;
        for (int i = 0; i < count; i++) {
            int offset = i * stride;
            Vector3f position = new Vector3f(vertices.getFloat(offset), vertices.getFloat(offset + 4),
                    vertices.getFloat(offset + 8));
            min.min(position);
            max.max(position);
            if (skinned) {
                for (int c = 0; c < 3; c++) {
                    skinNormals[i * 4 + c] = vertices.getFloat(offset + OFFSET_NORMAL + c * 4);
                }
                skinNormals[i * 4 + 3] = Math.clamp(vertices.getInt(offset + stride - BONE_FROM_END), 0,
                        MAX_SKIN_BONES - 1);
            }
        }

        GLMeshData result = new GLMeshData();
        result.setVertices(vertices, stride, count);
        result.setVertexColor(format.endsWith("c"));
        result.setSkinNormals(skinNormals);
        result.setIndices(subMesh.getIndices());
        result.setBoneMapping(subMesh.getBoneMapping());
        result.setMaterialInfo(subMesh.getMaterialInfo());
        if (count > 0) {
            result.setBounds(new Vector3f(min).add(max).mul(0.5f), min.distance(max) * 0.5f);
        }
        return result;
    }
}
