package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.lwjgl.system.MemoryUtil;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Material;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderLibrary;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderProgram;

import java.io.File;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL32.GL_DEPTH_CLAMP;

/**
 * High-performance OpenGL mesh holder using VAO/VBO/EBO.
 * <p>
 * This class uploads mesh data to GPU memory on construction and provides a very fast render() method that performs a
 * single draw call. It manages vertex buffers for positions, normals, texture coordinates and an optional element array
 * buffer (indices).
 */
public class GLMesh {

    private boolean isVisible;

    private int vaoId;
    private int vboVertices;
    private int vboNormals;
    private int vboTexCoords;
    private int eboIndices;

    private int indexCount;
    private int vertexCount;

    private final String name;
    private final Material material;

    /**
     * Creates a GPU-resident mesh from GLMeshData and associated data directory (used to resolve textures/materials).
     *
     * @param data          prepared mesh data
     * @param dataDirectory base directory for material/texture lookup
     */
    public GLMesh(GLMeshData data, File dataDirectory) {
        this.name = data.getName();
        this.isVisible = data.isVisible();

        String shaderName = data.getMaterialInfo() != null
                ? data.getMaterialInfo().getShaderName()
                : "alDefault.fx";

        ShaderProgram shader = ShaderLibrary.getShader(shaderName);
        this.material = new Material(data.getMaterialInfo(), shader, dataDirectory);

        uploadToGPU(data);
    }

    /**
     * Upload data to GPU. Called once on construction.
     */
    private void uploadToGPU(GLMeshData data) {
        // VAO erstellen
        vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);

        // Vertices (Position) - Location 0
        if (data.getVertices() != null) {
            vboVertices = createVBO(data.getVertices());
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 0, 0);
            glEnableVertexAttribArray(0);
        }

        // Normals - Location 1
        if (data.getNormals() != null) {
            vboNormals = createVBO(data.getNormals());
            glVertexAttribPointer(1, 3, GL_FLOAT, false, 0, 0);
            glEnableVertexAttribArray(1);
        }

        // Texture Coordinates - Location 2
        if (data.getTexCoords() != null) {
            vboTexCoords = createVBO(data.getTexCoords());
            glVertexAttribPointer(2, 2, GL_FLOAT, false, 0, 0);
            glEnableVertexAttribArray(2);
        }

        // Indices (Element Buffer)
        if (data.getIndices() != null) {
            eboIndices = createEBO(data.getIndices());
            indexCount = data.getIndices().length;
        } else {
            vertexCount = data.getVertices().length / 3;
        }

        // Unbind VAO
        glBindVertexArray(0);
    }

    /**
     * Creates a VBO on the GPU and uploads float data.
     *
     * @param data float array to upload
     *
     * @return generated VBO id
     */
    private int createVBO(float[] data) {
        FloatBuffer buffer = null;
        try {
            buffer = MemoryUtil.memAllocFloat(data.length);
            buffer.put(data).flip();

            int vboId = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, vboId);
            glBufferData(GL_ARRAY_BUFFER, buffer, GL_STATIC_DRAW);

            return vboId;
        } finally {
            if (buffer != null) {
                // System.out.println("Freeing VBO FloatBuffer memory");
                MemoryUtil.memFree(buffer);
            }
        }
    }

    /**
     * Creates an element buffer (EBO) and uploads index data.
     *
     * @param indices integer index array
     *
     * @return generated EBO id
     */
    private int createEBO(int[] indices) {
        IntBuffer buffer = null;
        try {
            buffer = MemoryUtil.memAllocInt(indices.length);
            buffer.put(indices).flip();

            int eboId = glGenBuffers();
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboId);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, buffer, GL_STATIC_DRAW);

            return eboId;
        } finally {
            if (buffer != null) {
                // System.out.println("Freeing EBO IntBuffer memory");
                MemoryUtil.memFree(buffer);
            }
        }
    }

    /**
     * Renders the mesh with a single draw call. The material is bound and common OpenGL state for depth testing and
     * blending is managed here.
     */
    public void render() {
        material.bind();
        glEnable(GL_DEPTH_TEST);
        if (material.requiresTransparency()) {
            glEnable(GL_BLEND);
            glBlendFunc(GL_ONE, GL_ONE);
            glDepthMask(false);
        }
        if (material.getShaderName().equalsIgnoreCase("MeshShadowVolume.fx")) {
            glColorMask(false, false, false, false);
            glDepthMask(false);
            glEnable(GL_STENCIL_TEST);
            glEnable(GL_DEPTH_CLAMP);
            glStencilOpSeparate(GL_FRONT, GL_KEEP, GL_INCR_WRAP, GL_KEEP);
            glStencilOpSeparate(GL_BACK, GL_KEEP, GL_DECR_WRAP, GL_KEEP);
        }

        glBindVertexArray(vaoId);

        if (indexCount > 0) {
            // Indexed Drawing (beste Performance)
            glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0);
        } else {
            // Non-indexed Drawing (fallback)
            glDrawArrays(GL_TRIANGLES, 0, vertexCount);
        }

        glBindVertexArray(0);

        material.unbind();
        if (material.requiresTransparency()) {
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_CLAMP);
            glDisable(GL_STENCIL_TEST);
            glDepthMask(true);
            glColorMask(true, true, true, true);
            glCullFace(GL_BACK);
        }
    }

    /**
     * Releases GPU resources allocated by this mesh. This must be called when the mesh is no longer needed to avoid
     * leaking GPU memory.
     */
    public void cleanup() {
        glDisableVertexAttribArray(0);
        glDisableVertexAttribArray(1);
        glDisableVertexAttribArray(2);

        glBindBuffer(GL_ARRAY_BUFFER, 0);
        if (vboVertices != 0) glDeleteBuffers(vboVertices);
        if (vboNormals != 0) glDeleteBuffers(vboNormals);
        if (vboTexCoords != 0) glDeleteBuffers(vboTexCoords);
        if (eboIndices != 0) glDeleteBuffers(eboIndices);

        glBindVertexArray(0);
        glDeleteVertexArrays(vaoId);
    }

    public String getName() {
        return name;
    }

    public Material getMaterial() {
        return material;
    }

    public boolean isVisible() {
        return isVisible;
    }

    public void setVisible(boolean visible) {
        isVisible = visible;
    }
}