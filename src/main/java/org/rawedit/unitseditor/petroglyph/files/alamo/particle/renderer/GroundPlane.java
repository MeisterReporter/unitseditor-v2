package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderLibrary;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderProgram;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Simple ground plane grid for orientation in particle viewer.
 * Renders a checkered grid at Y=0 to help visualize particle positions.
 */
public class GroundPlane {

    private int vao, vbo, ebo;
    private int indexCount;
    private ShaderProgram shader;

    private static final float GRID_SIZE = 100.0f;
    private static final int GRID_DIVISIONS = 20;

    public GroundPlane() {
        this.shader = ShaderLibrary.getShader("Ground.fx");
        createGrid();
    }

    private void createGrid() {
        // Create grid vertices
        int verticesPerSide = GRID_DIVISIONS + 1;
        int totalVertices = verticesPerSide * verticesPerSide;
        float[] vertices = new float[totalVertices * 6]; // pos(3) + color(3)

        float cellSize = GRID_SIZE / GRID_DIVISIONS;
        float halfSize = GRID_SIZE / 2.0f;

        int idx = 0;
        for (int z = 0; z <= GRID_DIVISIONS; z++) {
            for (int x = 0; x <= GRID_DIVISIONS; x++) {
                float xPos = x * cellSize - halfSize;
                float zPos = z * cellSize - halfSize;

                // Position
                vertices[idx++] = xPos;
                vertices[idx++] = 0.0f;
                vertices[idx++] = zPos;

                // Checkerboard color
                boolean isDark = ((x + z) % 2) == 0;
                float gray = isDark ? 0f : 1f;
                vertices[idx++] = gray;
                vertices[idx++] = gray;
                vertices[idx++] = gray;
            }
        }

        // Create indices for triangles
        int numQuads = GRID_DIVISIONS * GRID_DIVISIONS;
        int[] indices = new int[numQuads * 6]; // 2 triangles per quad

        idx = 0;
        for (int z = 0; z < GRID_DIVISIONS; z++) {
            for (int x = 0; x < GRID_DIVISIONS; x++) {
                int topLeft = z * verticesPerSide + x;
                int topRight = topLeft + 1;
                int bottomLeft = (z + 1) * verticesPerSide + x;
                int bottomRight = bottomLeft + 1;

                // First triangle (counter-clockwise from above: topLeft -> topRight -> bottomLeft)
                indices[idx++] = topLeft;
                indices[idx++] = topRight;
                indices[idx++] = bottomLeft;

                // Second triangle (counter-clockwise from above: topRight -> bottomRight -> bottomLeft)
                indices[idx++] = topRight;
                indices[idx++] = bottomRight;
                indices[idx++] = bottomLeft;
            }
        }

        indexCount = indices.length;

        // Upload to GPU
        FloatBuffer vertexBuffer = null;
        try {
            vertexBuffer = MemoryUtil.memAllocFloat(vertices.length);
            vertexBuffer.put(vertices).flip();

            vao = glGenVertexArrays();
            vbo = glGenBuffers();
            ebo = glGenBuffers();

            glBindVertexArray(vao);

            // Vertex buffer
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, vertexBuffer, GL_STATIC_DRAW);

            // Position attribute (location 0)
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 6 * Float.BYTES, 0);

            // Color attribute (location 1)
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 3, GL_FLOAT, false, 6 * Float.BYTES, 3 * Float.BYTES);

            // Index buffer
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);

            glBindVertexArray(0);

        } finally {
            if (vertexBuffer != null) {
                MemoryUtil.memFree(vertexBuffer);
            }
        }
    }

    /**
     * Renders the ground plane.
     */
    public void render(Camera camera, int width, int height) {
        Matrix4f projection = new Matrix4f().perspective(
                (float) Math.toRadians(45.0f),
                (float) width / height,
                0.1f,
                10000.0f
        );

        Matrix4f view = camera.getViewMatrix();
        Matrix4f model = new Matrix4f().identity();

        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(true);

        shader.bind();
        shader.setUniform("projection", projection);
        shader.setUniform("view", view);
        shader.setUniform("model", model);

        glBindVertexArray(vao);
        glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0);
        glBindVertexArray(0);

        shader.unbind();
    }

    public void cleanup() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        glDeleteBuffers(ebo);
    }
}