package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.GLMesh;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.GLModel;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer.ParticleRenderer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL11.*;

/**
 * Main renderer for ALO models.
 * <p>
 * Manages OpenGL initialization, shader setup, camera and the render loop.
 */
public class AlamoRenderer {

    private static final Logger log = Logger.getClientInstance();

    private double renderTime = 0;

    private Camera camera;

    private GLModel currentModel;
    private ParticleRenderer particleRenderer;

    private int width;
    private int height;

    // Lighting
    // TODO: Make light position configurable
    private Vector3f lightPos = new Vector3f(5.0f, -5.0f, 5.0f).mul(1000);
    // TODO: Make light color configurable
    private Vector3f lightColor = new Vector3f(1.0f, 1.0f, 1.0f);
    private Vector4f backgroundColor = new Vector4f(0.5f, 0.5f, 0.5f, 1.0f);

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
        glClearColor(backgroundColor.x, backgroundColor.y, backgroundColor.z, backgroundColor.w);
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
     * Loads a particle system into the renderer. Existing particle resources are cleaned up.
     *
     * @param particleFile parsed particle file
     */
    public void loadParticleSystem(ParticleFile particleFile) {
        if (particleRenderer != null) {
            particleRenderer.cleanup();
        }

        ShaderProgram particleShader = ShaderLibrary.getShader("Particle.fx");
        particleRenderer = new ParticleRenderer(particleFile, particleShader);

        log.message("Loaded particle system with " + particleFile.getEmitters().size() + " emitters");
    }

    /**
     * Updates dynamic content (particles).
     */
    public void update(double deltaTime) {
        if (particleRenderer != null) {
            particleRenderer.update(deltaTime);
        }
        increaseTime(deltaTime);
    }

    /**
     * Executes a single frame render pass. The method sets up projection, view and model matrices and binds per-mesh
     * shaders/uniforms before issuing draw calls.
     */
    public void render() {
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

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

        // Render particles
        if (particleRenderer != null) {
            particleRenderer.setLightColor(lightColor);
            particleRenderer.setLightPos(lightPos);
            particleRenderer.render(camera, width, height);
        }
        // Render Model
        if (currentModel != null) {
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
                shader.setUniform("time", (long) (renderTime * 1E9));
                shader.setUniform("Colorization", new Vector4f(1, 1, 1, 1));

                mesh.render();
            }
            // Render Model
            currentModel.render();
        }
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
        if (particleRenderer != null) {
            particleRenderer.cleanup();
        }
        ShaderLibrary.cleanup();
    }

    public Camera getCamera() {
        return camera;
    }

    private void increaseTime(double delta) {
        renderTime += delta;
        if (renderTime < 0) renderTime = 0;
    }

    public double getTimeSeconds() {
        return renderTime;
    }

    public List<GLMesh> getMeshes() {
        if (currentModel == null) return new ArrayList<>();
        return new ArrayList<>(currentModel.getMeshes());
    }

    public ParticleRenderer getParticleRenderer() {
        return particleRenderer;
    }
}