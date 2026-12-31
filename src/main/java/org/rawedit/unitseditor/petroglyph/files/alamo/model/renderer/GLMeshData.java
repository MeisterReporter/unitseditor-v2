package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;

import java.nio.ByteBuffer;

/**
 * Container for mesh data prepared for OpenGL upload.
 * <p>
 * The vertices keep the layout of the ALO file and stay in the space of the file: that of the mesh's bone, or of the
 * model for a skinned mesh. This class is used as an intermediate representation before creating a GPU-resident GLMesh.
 */
public class GLMeshData {

    private String name = "";
    private boolean visible = true;
    private MaterialInfo materialInfo;

    private ByteBuffer vertices;
    private int stride;
    private int vertexCount;
    private boolean vertexColor;
    private float[] skinNormals;
    private int[] indices = new int[0];

    private int boneIndex = -1;
    private int[] boneMapping = new int[0];
    private Vector3f center = new Vector3f();
    private float radius;

    /**
     * Optional human-readable mesh name.
     */
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * Returns visibility flag parsed from the source mesh chunk.
     */
    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    /**
     * Material information parsed from the ALO file (can be null).
     */
    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }

    public void setMaterialInfo(MaterialInfo materialInfo) {
        this.materialInfo = materialInfo;
    }

    /**
     * Frees the vertices.
     */
    void release() {
        MemoryUtil.memFree(vertices);
        vertices = null;
    }

    /**
     * Buffer with the vertices as in the file, allocated with {@link MemoryUtil}.
     */
    public ByteBuffer getVertices() {
        return vertices;
    }

    public void setVertices(ByteBuffer vertices, int stride, int vertexCount) {
        this.vertices = vertices;
        this.stride = stride;
        this.vertexCount = vertexCount;
    }

    /**
     * Bytes per vertex.
     */
    public int getStride() {
        return stride;
    }

    public int getVertexCount() {
        return vertexCount;
    }

    /**
     * Whether the vertex format of the file has a colour. The bytes are there in any case, but only then valid.
     */
    public boolean hasVertexColor() {
        return vertexColor;
    }

    public void setVertexColor(boolean vertexColor) {
        this.vertexColor = vertexColor;
    }

    /**
     * Normals of a skinned mesh with the number of the bone as fourth component, as the skinning effects read them, or
     * null.
     */
    public float[] getSkinNormals() {
        return skinNormals;
    }

    public void setSkinNormals(float[] skinNormals) {
        this.skinNormals = skinNormals;
    }

    /**
     * Returns triangle indices (3 integers per triangle).
     */
    public int[] getIndices() {
        return indices;
    }

    public void setIndices(int[] indices) {
        this.indices = indices;
    }

    /**
     * The bone the mesh hangs on, -1 for none.
     */
    public int getBoneIndex() {
        return boneIndex;
    }

    public void setBoneIndex(int boneIndex) {
        this.boneIndex = boneIndex;
    }

    /**
     * Bones of the skeleton that the bone numbers of a skinned mesh stand for, empty for other meshes.
     */
    public int[] getBoneMapping() {
        return boneMapping;
    }

    public void setBoneMapping(int[] boneMapping) {
        this.boneMapping = boneMapping;
    }

    /**
     * Centre of the vertices.
     */
    public Vector3f getCenter() {
        return center;
    }

    public float getRadius() {
        return radius;
    }

    public void setBounds(Vector3f center, float radius) {
        this.center = center;
        this.radius = radius;
    }
}
