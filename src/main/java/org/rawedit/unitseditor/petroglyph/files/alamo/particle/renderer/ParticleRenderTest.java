package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.lwjgl.BufferUtils;
import org.joml.Matrix4f;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderProgram;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL32.*;

/**
 * Test renderer that draws a few hard-coded particles at known positions. Use this to verify the particle rendering
 * pipeline works independently of the parser.
 */
public class ParticleRenderTest {

    private int vao, vbo;
    private ShaderProgram shader;
    private FloatBuffer testBuffer;

    public ParticleRenderTest(ShaderProgram shader) {
        this.shader = shader;
        createTestParticles();
    }

    private void createTestParticles() {
        vao = glGenVertexArrays();
        vbo = glGenBuffers();

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);

        // Position (3) + Color (4) + Size (1) = 8 floats per particle
        int stride = 8 * Float.BYTES;

        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0);

        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 4, GL_FLOAT, false, stride, 3 * Float.BYTES);

        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 1, GL_FLOAT, false, stride, 7 * Float.BYTES);

        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindVertexArray(0);

        // Create test data: 5 particles in a line
        testBuffer = BufferUtils.createFloatBuffer(5 * 8);

        // Particle 0: At origin, white, large
        testBuffer.put(0.0f).put(5.0f).put(0.0f);  // Position (5 units above ground)
        testBuffer.put(1.0f).put(1.0f).put(1.0f).put(1.0f);  // White, full alpha
        testBuffer.put(5.0f);  // Large size

        // Particle 1: Red, to the left
        testBuffer.put(-10.0f).put(5.0f).put(0.0f);
        testBuffer.put(1.0f).put(0.0f).put(0.0f).put(1.0f);  // Red
        testBuffer.put(5.0f);

        // Particle 2: Green, to the right
        testBuffer.put(10.0f).put(5.0f).put(0.0f);
        testBuffer.put(0.0f).put(1.0f).put(0.0f).put(1.0f);  // Green
        testBuffer.put(5.0f);

        // Particle 3: Blue, forward
        testBuffer.put(0.0f).put(5.0f).put(-10.0f);
        testBuffer.put(0.0f).put(0.0f).put(1.0f).put(1.0f);  // Blue
        testBuffer.put(5.0f);

        // Particle 4: Yellow, back
        testBuffer.put(0.0f).put(5.0f).put(10.0f);
        testBuffer.put(1.0f).put(1.0f).put(0.0f).put(1.0f);  // Yellow
        testBuffer.put(5.0f);

        testBuffer.flip();
    }

    public void render(Camera camera, int width, int height) {
        Matrix4f projection = new Matrix4f().perspective(
                (float) Math.toRadians(45.0f),
                (float) width / height,
                0.1f,
                10000.0f
        );

        Matrix4f view = camera.getViewMatrix();
        Matrix4f model = new Matrix4f().identity();

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDepthMask(false);
        glEnable(GL_PROGRAM_POINT_SIZE);

        shader.bind();
        shader.setUniform("projection", projection);
        shader.setUniform("view", view);
        shader.setUniform("model", model);

        // Upload test data
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, testBuffer, GL_DYNAMIC_DRAW);

        glBindVertexArray(vao);
        glDrawArrays(GL_POINTS, 0, 5);
        glBindVertexArray(0);

        shader.unbind();

        glDisable(GL_PROGRAM_POINT_SIZE);
        glDepthMask(true);
        glDisable(GL_BLEND);
    }

    public void cleanup() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
    }
}