package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import javafx.geometry.Point2D;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.vertice.Vertice;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

/**
 * The geometry of a mesh that is drawn with one material.
 * <p>
 * The vertices stay the bytes of the file. {@link #getVertexData()} with the offsets below is the direct way to them,
 * {@link #getVertices()}, {@link #getUVMap()} and {@link #getVerticesIndex()} are views made on first use.
 */
public class SubMeshChunk {

    /**
     * Bytes per vertex of the older layout (chunk 0x10005).
     */
    public static final int STRIDE_LEGACY = 128;
    /**
     * Bytes per vertex of the common layout (chunk 0x10007), which has 16 unused bytes in front of the bone indices.
     */
    public static final int STRIDE_STANDARD = 144;

    public static final int OFFSET_POSITION = 0;
    public static final int OFFSET_NORMAL = 12;
    public static final int OFFSET_TEX_COORD = 24;
    public static final int OFFSET_TANGENT = 56;
    public static final int OFFSET_BINORMAL = 68;
    public static final int OFFSET_COLOR = 80;

    private String name = "";
    private boolean visible = true;
    private MaterialInfo materialInfo;

    private int vertexCount = 0;
    private int triangleCount = 0;
    private int stride = STRIDE_STANDARD;
    private String vertexFormat = "";
    private ByteBuffer vertexData = ByteBuffer.allocate(0);
    private int[] indices = new int[0];
    private int[] boneMapping = new int[0];

    // Views
    private ArrayList<Vertice> vertices;
    private ArrayList<Integer> verticesIndex;
    private ArrayList<Point2D> uvMap;

    public void setVertexData(byte[] data, int stride, int vertexCount) {
        this.vertexData = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        this.stride = stride;
        this.vertexCount = vertexCount;
        this.vertices = null;
        this.uvMap = null;
    }

    /**
     * The vertices as in the file, little-endian. Read with absolute offsets only and do not modify it.
     */
    public ByteBuffer getVertexData() {
        return vertexData;
    }

    /**
     * Bytes per vertex, {@link #STRIDE_LEGACY} or {@link #STRIDE_STANDARD}.
     */
    public int getStride() {
        return stride;
    }

    public int getVertexCount() {
        return vertexCount;
    }

    public int getTriangleCount() {
        return triangleCount;
    }

    /**
     * Three vertex indices per triangle.
     */
    public int[] getIndices() {
        return indices;
    }

    public void setIndices(int[] indices) {
        this.indices = indices;
        this.triangleCount = indices.length / 3;
        this.verticesIndex = null;
    }

    /**
     * Name of the Direct3D vertex declaration, e.g. "alD3dVertNU2U3U3".
     */
    public String getVertexFormat() {
        return vertexFormat;
    }

    public void setVertexFormat(String vertexFormat) {
        this.vertexFormat = vertexFormat;
    }

    /**
     * Skeleton bones the bone indices of the vertices refer to. Empty for a mesh that moves as a whole.
     */
    public int[] getBoneMapping() {
        return boneMapping;
    }

    public void setBoneMapping(int[] boneMapping) {
        this.boneMapping = boneMapping;
    }

    /**
     * Whether every vertex follows a bone of its own. The vertices of such a mesh are stored in model space, those of
     * any other in the space of the mesh's bone.
     */
    public boolean isSkinned() {
        return boneMapping.length > 0;
    }

    /**
     * The skeleton bone a vertex of a skinned mesh follows, -1 if there is none. The original files use a single bone
     * with full weight per vertex.
     */
    public int getVertexBone(int vertex) {
        int palette = vertexData.getInt(vertex * stride + stride - 32);
        return palette >= 0 && palette < boneMapping.length ? boneMapping[palette] : -1;
    }

    // --------
    // Views --
    // --------

    /**
     * Frees the memory of the views. They are made again when they are needed.
     */
    public void releaseViews() {
        vertices = null;
        verticesIndex = null;
        uvMap = null;
    }

    public ArrayList<Vertice> getVertices() {
        if (vertices == null) {
            vertices = new ArrayList<>(vertexCount);
            for (int i = 0; i < vertexCount; i++) {
                int offset = i * stride + OFFSET_POSITION;
                vertices.add(new Vertice(vertexData.getFloat(offset), vertexData.getFloat(offset + 4),
                        vertexData.getFloat(offset + 8)));
            }
        }
        return vertices;
    }

    public ArrayList<Integer> getVerticesIndex() {
        if (verticesIndex == null) {
            verticesIndex = new ArrayList<>(indices.length);
            for (int index : indices) verticesIndex.add(index);
        }
        return verticesIndex;
    }

    /**
     * The first set of texture coordinates.
     */
    public ArrayList<Point2D> getUVMap() {
        if (uvMap == null) {
            uvMap = new ArrayList<>(vertexCount);
            for (int i = 0; i < vertexCount; i++) {
                int offset = i * stride + OFFSET_TEX_COORD;
                uvMap.add(new Point2D(vertexData.getFloat(offset), vertexData.getFloat(offset + 4)));
            }
        }
        return uvMap;
    }

    // ------------------
    // Getter & Setter --
    // ------------------

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }

    public void setMaterialInfo(MaterialInfo materialInfo) {
        this.materialInfo = materialInfo;
    }
}
