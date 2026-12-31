package org.rawedit.unitseditor.components.editors.alamo;

import javafx.scene.paint.Color;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;

/**
 * Draws the lines of the viewport that are not part of the model: the ground grid, bones and frames around the
 * selection. All methods need the OpenGL context.
 */
final class OverlayRenderer {

    private static final String VERTEX_SHADER = """
            #version 330 core
            layout(location = 0) in vec3 position;
            layout(location = 1) in vec3 color;
            uniform mat4 matrix;
            out vec3 lineColor;
            void main() {
                lineColor = color;
                gl_Position = matrix * vec4(position, 1.0);
            }
            """;
    private static final String FRAGMENT_SHADER = """
            #version 330 core
            in vec3 lineColor;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(lineColor, 1.0);
            }
            """;

    private static final Color GRID = Color.gray(0.35);
    private static final Color GRID_X = Color.rgb(170, 70, 70);
    private static final Color GRID_Y = Color.rgb(80, 150, 80);
    private static final int GRID_LINES = 10;

    private final int program;
    private final int matrixLocation;
    private final int vao;
    private final int vbo;

    private float gridSpacing;
    private float[] grid = new float[0];

    OverlayRenderer() {
        int vertex = compile(GL_VERTEX_SHADER, VERTEX_SHADER);
        int fragment = compile(GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        program = glCreateProgram();
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        glLinkProgram(program);
        glDeleteShader(vertex);
        glDeleteShader(fragment);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            throw new IllegalStateException("Overlay shader: " + glGetProgramInfoLog(program));
        }
        matrixLocation = glGetUniformLocation(program, "matrix");

        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        int stride = LineBatch.FLOATS_PER_VERTEX * Float.BYTES;
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 3L * Float.BYTES);
        glBindVertexArray(0);
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            throw new IllegalStateException("Overlay shader: " + glGetShaderInfoLog(shader));
        }
        return shader;
    }

    /**
     * Draws the ground grid. Its cells get larger with the distance of the camera.
     */
    void drawGrid(Matrix4f matrix, float distance) {
        float spacing = (float) Math.pow(10, Math.floor(Math.log10(Math.max(1, distance))));
        if (spacing != gridSpacing) {
            gridSpacing = spacing;
            LineBatch batch = new LineBatch();
            float end = spacing * GRID_LINES;
            for (int i = -GRID_LINES; i <= GRID_LINES; i++) {
                float offset = i * spacing;
                batch.add(RenderSpace.toRenderer(-end, offset, 0), RenderSpace.toRenderer(end, offset, 0),
                        i == 0 ? GRID_X : GRID);
                batch.add(RenderSpace.toRenderer(offset, -end, 0), RenderSpace.toRenderer(offset, end, 0),
                        i == 0 ? GRID_Y : GRID);
            }
            grid = batch.toArray();
        }
        draw(matrix, grid, true);
    }

    /**
     * @param depthTest whether the model hides lines behind it
     */
    void draw(Matrix4f matrix, float[] lines, boolean depthTest) {
        if (lines.length == 0) return;
        glUseProgram(program);
        glUniformMatrix4fv(matrixLocation, false, matrix.get(new float[16]));
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, lines, GL_DYNAMIC_DRAW);
        glDisable(GL_BLEND);
        glDepthMask(true);
        if (!depthTest) glDisable(GL_DEPTH_TEST);
        glDrawArrays(GL_LINES, 0, lines.length / LineBatch.FLOATS_PER_VERTEX);
        glEnable(GL_DEPTH_TEST);
        glBindVertexArray(0);
        glUseProgram(0);
    }

    /**
     * Draws a line between two points of the file's space into a batch.
     */
    static void line(LineBatch batch, Vector3f from, Vector3f to, Color color) {
        batch.add(RenderSpace.toRenderer(from), RenderSpace.toRenderer(to), color);
    }

    void dispose() {
        glDeleteProgram(program);
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
    }
}
