package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL11.*;

/**
 * Main renderer for ALO models.
 * <p>
 * Manages OpenGL initialization, shader setup, camera and the render loop.
 */
public class ModelRenderer {

    private static final Logger log = Logger.getClientInstance();

    private long renderTimeNs = 0;

    private Camera camera;

    private GLModel currentModel;

    private int width;
    private int height;

    // Lighting
    // TODO: Make light position configurable
    private Vector3f lightPos = new Vector3f(5.0f, -5.0f, 5.0f).mul(1000);
    // TODO: Make light color configurable
    private Vector3f lightColor = new Vector3f(1.0f, 1.0f, 1.0f);

    /**
     * Initializes OpenGL context and renderer state.
     *
     * @param width  initial viewport width
     * @param height initial viewport height
     *
     * @throws Exception when shader initialization fails
     */
    public void init(int width, int height) throws Exception {
        this.width = width;
        this.height = height;

        // OpenGL Context
        GL.createCapabilities();

        // OpenGL Settings
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_CULL_FACE);
        glCullFace(GL_BACK);

        // Initialize Shader
        ShaderLibrary.initialize();

        // Camera
        camera = new Camera();

        // Clear Color
        // TODO: Make Background Color configurable
        glClearColor(0.1f, 0.1f, 0.1f, 1.0f);
    }

    /**
     * Loads an ALO model into the renderer. Existing model resources are cleaned up before loading the new model.
     *
     * @param aloFile       parsed ALO file
     * @param dataDirectory directory used for texture/material lookup
     */
    public void loadModel(AlamoObjectFile aloFile, File dataDirectory) {
        if (currentModel != null) {
            currentModel.cleanup();
        }

        currentModel = GLModel.loadFromAlo(aloFile, dataDirectory);

        log.message("Loaded model with " + currentModel.getMeshes().size() + " meshes");
    }

    /**
     * Executes a single frame render pass. The method sets up projection, view and model matrices and binds per-mesh
     * shaders/uniforms before issuing draw calls.
     */
    public void render() {
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

        if (currentModel == null) return;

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

        for (GLMesh mesh : currentModel.getMeshes()) {
            if (!mesh.isVisible()) continue;
            ShaderProgram shader = mesh.getMaterial().getShader();
            shader.bind();

            // Set Common Uniforms for all shaders
            shader.setUniform("projection", projection);
            shader.setUniform("view", view);
            shader.setUniform("model", model);
            shader.setUniform("lightPos", lightPos);
            shader.setUniform("viewPos", camera.getPosition());
            shader.setUniform("lightColor", lightColor);
            shader.setUniform("time", (renderTimeNs / 1E9f));
            shader.setUniform("Colorization", new Vector4f(1, 1, 1, 1));

            mesh.render();
        }

        // Render Model
        currentModel.render();
    }

    /**
     * Resizes the viewport and updates internal width/height.
     */
    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
        glViewport(0, 0, width, height);
    }

    /**
     * Cleanup renderer resources and shaders.
     */
    public void cleanup() {
        if (currentModel != null) {
            currentModel.cleanup();
        }
        ShaderLibrary.cleanup();
    }

    public Camera getCamera() {
        return camera;
    }

    public void increaseTime(long delta) {
        renderTimeNs += delta;
        if (renderTimeNs < 0) renderTimeNs = 0;
    }

    public float getTimeSeconds() {
        return renderTimeNs / 1E9f;
    }

    public List<GLMesh> getMeshes() {
        if (currentModel == null) return new ArrayList<>();
        return new ArrayList<>(currentModel.getMeshes());
    }
}