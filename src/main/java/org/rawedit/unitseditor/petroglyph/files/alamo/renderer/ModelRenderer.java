package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;

import java.net.URL;

import static org.lwjgl.opengl.GL11.*;

/**
 * Haupt-Renderer für ALO-Models
 */
public class ModelRenderer {

    private static final Logger log = Logger.getClientInstance();

    private long window;
    private ShaderProgram shader;
    private Camera camera;

    private GLModel currentModel;

    private int width;
    private int height;

    // Lighting
    // TODO: Make light position configurable
    private Vector3f lightPos = new Vector3f(5.0f, 5.0f, 5.0f).mul(1000);
    // TODO: Make light color configurable
    private Vector3f lightColor = new Vector3f(1.0f, 1.0f, 1.0f);

    /**
     * Initialisiert OpenGL Context
     */
    public void init(int width, int height) throws Exception {
        this.width = width;
        this.height = height;

        // GLFW Window erstellen (oder existierende nutzen)
        // Für JavaFX Integration siehe nächster Teil

        // OpenGL Context
        GL.createCapabilities();

        // OpenGL Settings
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);

        // Shader laden
        URL vertexShader = getClass().getClassLoader().getResource("org/rawedit/unitseditor/assets/shader/vertex/v_alamo.glsl");
        URL fragmentShader = getClass().getClassLoader().getResource("org/rawedit/unitseditor/assets/shader/fragment/f_alamo.glsl");
        shader = new ShaderProgram(vertexShader, fragmentShader);

        // Camera
        camera = new Camera();

        // Clear Color
        // TODO: Make Background Color configurable
        glClearColor(0.1f, 0.1f, 0.1f, 1.0f);
    }

    /**
     * Lädt ein ALO-Model
     */
    public void loadModel(AlamoObjectFile aloFile) {
        if (currentModel != null) {
            currentModel.cleanup();
        }

        currentModel = GLModel.loadFromAlo(aloFile);

        log.message("Loaded model with " + currentModel.getMeshes().size() + " meshes");
    }

    /**
     * Render Loop
     */
    public void render() {
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        if (currentModel == null) return;

        shader.bind();

        // Matrices
        Matrix4f projection = new Matrix4f().perspective(
                (float) Math.toRadians(45.0f),
                (float) width / height,
                0.1f,
                // TODO: Make zFar Configurable
                10000.0f
        );

        Matrix4f view = camera.getViewMatrix();

        Matrix4f model = new Matrix4f().identity();

        // Set Uniforms
        shader.setUniform("projection", projection);
        shader.setUniform("view", view);
        shader.setUniform("model", model);

        shader.setUniform("lightPos", lightPos);
        shader.setUniform("viewPos", camera.getPosition());
        shader.setUniform("lightColor", lightColor);
        // TODO: Add support for textures
        shader.setUniform("objectColor", new Vector3f(0.8f, 0.8f, 0.8f));
        shader.setUniform("useTexture", false);

        // Render Model
        currentModel.render();

        shader.unbind();
    }

    /**
     * Resize
     */
    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
        glViewport(0, 0, width, height);
    }

    /**
     * Cleanup
     */
    public void cleanup() {
        if (currentModel != null) {
            currentModel.cleanup();
        }
        if (shader != null) {
            shader.cleanup();
        }
    }

    public Camera getCamera() {
        return camera;
    }
}