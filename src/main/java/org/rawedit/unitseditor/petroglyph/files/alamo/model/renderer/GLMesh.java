package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Material;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.SceneFrame;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Attribute;

import static org.lwjgl.opengl.GL33.*;

/**
 * OpenGL mesh holder using VAO/VBO/EBO.
 * <p>
 * This class uploads mesh data to GPU memory on construction and draws it with its material.
 */
public class GLMesh {

    private boolean visible;

    private final int vaoId;
    private final int vboVertices;
    private final int vboSkinNormals;
    private final int eboIndices;
    private final int indexCount;

    private final String name;
    private final Material material;
    private final int boneIndex;
    private final int[] boneMapping;
    private final Vector3f center;
    private final float radius;

    /**
     * Creates a GPU-resident mesh from GLMeshData.
     *
     * @param data prepared mesh data
     */
    public GLMesh(GLMeshData data) {
        this.name = data.getName();
        this.visible = data.isVisible();
        this.boneIndex = data.getBoneIndex();
        this.boneMapping = data.getBoneMapping();
        this.center = data.getCenter();
        this.radius = data.getRadius();
        this.material = new Material(data.getMaterialInfo(), data.hasVertexColor());

        vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);
        vboVertices = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboVertices);
        glBufferData(GL_ARRAY_BUFFER, data.getVertices(), GL_STATIC_DRAW);

        int stride = data.getStride();
        attribute(Attribute.POSITION0, 3, stride, AloToGLConverter.OFFSET_POSITION);
        attribute(Attribute.NORMAL0, 3, stride, AloToGLConverter.OFFSET_NORMAL);
        Attribute[] texCoords = {Attribute.TEXCOORD0, Attribute.TEXCOORD1, Attribute.TEXCOORD2, Attribute.TEXCOORD3};
        for (int i = 0; i < texCoords.length; i++) {
            attribute(texCoords[i], 2, stride, AloToGLConverter.OFFSET_TEX_COORD + i * 8);
        }
        attribute(Attribute.TANGENT0, 3, stride, AloToGLConverter.OFFSET_TANGENT);
        attribute(Attribute.BINORMAL0, 3, stride, AloToGLConverter.OFFSET_BINORMAL);
        if (data.hasVertexColor()) {
            attribute(Attribute.COLOR0, 4, stride, AloToGLConverter.OFFSET_COLOR);
        }
        if (data.getSkinNormals() != null) {
            vboSkinNormals = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, vboSkinNormals);
            glBufferData(GL_ARRAY_BUFFER, data.getSkinNormals(), GL_STATIC_DRAW);
            attribute(Attribute.NORMAL0, 4, 0, 0);
        } else {
            vboSkinNormals = 0;
        }

        eboIndices = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboIndices);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, data.getIndices(), GL_STATIC_DRAW);
        indexCount = data.getIndices().length;

        glBindVertexArray(0);
    }

    private static void attribute(Attribute attribute, int components, int stride, int offset) {
        glEnableVertexAttribArray(attribute.ordinal());
        glVertexAttribPointer(attribute.ordinal(), components, GL_FLOAT, false, stride, offset);
    }

    /**
     * Draws the mesh with its material, which has to be prepared.
     *
     * @param world transform of the mesh in the space of the game
     */
    public void render(SceneFrame frame, Matrix4f world) {
        glBindVertexArray(vaoId);
        material.draw(frame, world, false, () -> glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0));
        glBindVertexArray(0);
    }

    /**
     * Releases GPU resources allocated by this mesh. This must be called when the mesh is no longer needed to avoid
     * leaking GPU memory.
     */
    public void cleanup() {
        material.release();
        glDeleteVertexArrays(vaoId);
        glDeleteBuffers(vboVertices);
        glDeleteBuffers(vboSkinNormals);
        glDeleteBuffers(eboIndices);
    }

    public String getName() {
        return name;
    }

    public Material getMaterial() {
        return material;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public int getTriangleCount() {
        return indexCount / 3;
    }

    /** The bone the mesh hangs on, -1 for none. */
    int getBoneIndex() {
        return boneIndex;
    }

    /** Whether every vertex follows a bone of its own. */
    boolean isSkinned() {
        return boneMapping.length > 0;
    }

    int[] getBoneMapping() {
        return boneMapping;
    }

    /** Centre of the vertices in the space of the mesh. */
    Vector3f getCenter() {
        return center;
    }

    float getRadius() {
        return radius;
    }
}
