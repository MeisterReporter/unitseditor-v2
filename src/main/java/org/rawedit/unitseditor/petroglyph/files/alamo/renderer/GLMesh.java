package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.lwjgl.system.MemoryUtil;
import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.MaterialInfo;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Hochperformanter OpenGL Mesh mit VAO/VBO/EBO
 * Alle Daten auf GPU → sehr schnelles Rendering
 */
public class GLMesh {
    
    private int vaoId;
    private int vboVertices;
    private int vboNormals;
    private int vboTexCoords;
    private int eboIndices;
    
    private int indexCount;
    private int vertexCount;
    
    private String name;
    private MaterialInfo materialInfo;
    
    /**
     * Erstellt GPU-Mesh aus GLMeshData
     */
    public GLMesh(GLMeshData data) {
        this.name = data.getName();
        this.materialInfo = data.getMaterialInfo();
        uploadToGPU(data);
    }
    
    /**
     * Upload zu GPU (einmal beim Laden, dann sehr schnell)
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
     * Erstellt VBO auf GPU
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
                MemoryUtil.memFree(buffer);
            }
        }
    }
    
    /**
     * Erstellt EBO (Index Buffer) auf GPU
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
                MemoryUtil.memFree(buffer);
            }
        }
    }
    
    /**
     * Rendert den Mesh (extrem schnell - nur ein Draw Call!)
     */
    public void render() {
        glBindVertexArray(vaoId);
        
        if (indexCount > 0) {
            // Indexed Drawing (beste Performance)
            glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0);
        } else {
            // Non-indexed Drawing (fallback)
            glDrawArrays(GL_TRIANGLES, 0, vertexCount);
        }
        
        glBindVertexArray(0);
    }
    
    /**
     * Cleanup - WICHTIG!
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
    
    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }
}