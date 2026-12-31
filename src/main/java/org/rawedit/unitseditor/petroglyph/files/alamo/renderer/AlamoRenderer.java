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
import org.rawedit.unitseditor.petroglyph.files.fx.FxLighting;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Attribute;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import static org.lwjgl.opengl.GL33.*;

/**
 * Main renderer for ALO models and particle systems.
 * <p>
 * Manages OpenGL initialization, camera, lights and the render loop. Shaders and textures come from
 * {@link RenderResources} and are loaded in the background; a mesh appears when its material is complete.
 */
public class AlamoRenderer {

    private static final Logger log = Logger.getClientInstance();

    private double renderTime = 0;

    private Camera camera;
    private boolean framed = false;

    private GLModel currentModel;
    private ParticleRenderer particleRenderer;

    private int width;
    private int height;

    private final FxLighting lighting = new FxLighting();
    private Vector4f teamColor;
    private Vector4f backgroundColor;
    private boolean wireframe = false;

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

        glClearColor(0.1f, 0.1f, 0.1f, 1.0f);

        // Initialize Shader
        ShaderLibrary.initialize();

        // Camera
        if (camera == null) camera = new Camera();
    }

    /**
     * Loads an ALO model into the renderer. Existing model resources are cleaned up before loading the new model. The
     * camera frames the first model; later ones, which usually are the same one after a change, leave it alone.
     *
     * @param aloFile       parsed ALO file; {@code null}, which the parser returns for other files, changes nothing
     * @param dataDirectory folder shaders and textures come from while {@link RenderResources} has no provider
     */
    public void loadModel(AlamoObjectFile aloFile, File dataDirectory) {
        if (aloFile == null) {
            log.error("There is no model to show");
            return;
        }
        RenderResources.useDirectory(dataDirectory);
        GLModel previous = currentModel;
        currentModel = GLModel.loadFromAlo(aloFile);
        // Released afterwards, so that both models can share textures
        if (previous != null) {
            previous.cleanup();
        }
        if (!framed) {
            framed = true;
            frameModel();
        }

        log.message("Loaded model with " + currentModel.getMeshes().size() + " meshes");
    }

    /**
     * Moves the camera so that the visible part of the model fills the view.
     */
    public void frameModel() {
        focus(currentModel == null ? null : currentModel.getBounds());
    }

    private void focus(float[] bounds) {
        if (bounds != null) {
            Vector3f center = SceneFrame.GAME_TO_VIEWER
                    .transformPosition(new Vector3f(bounds[0], bounds[1], bounds[2]));
            camera.focus(center, Math.max(bounds[3], 0.5f));
        }
    }

    /**
     * Loads a particle system into the renderer. Existing particle resources are cleaned up. As with models, the camera
     * frames the first one.
     *
     * @param particleFile parsed particle file
     */
    public void loadParticleSystem(ParticleFile particleFile) {
        if (particleRenderer != null) {
            particleRenderer.cleanup();
        }

        particleRenderer = new ParticleRenderer(particleFile);
        if (!framed) {
            framed = true;
            focus(ParticleRenderer.estimateBounds(particleFile));
        }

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
     * Executes a single frame render pass into the bound framebuffer.
     */
    public void render() {
        RenderStates.setWireframe(wireframe);
        RenderStates.reset();
        if (backgroundColor != null) {
            glClearColor(backgroundColor.x, backgroundColor.y, backgroundColor.z, backgroundColor.w);
        }
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT | GL_STENCIL_BUFFER_BIT);

        // Values of attributes a vertex format does not have. They belong to the context, not to a vertex array.
        for (Attribute attribute : Attribute.values()) {
            float value = attribute == Attribute.COLOR0 ? 1f : 0f;
            glVertexAttrib4f(attribute.ordinal(), value, value, value, 1f);
        }

        SceneFrame frame = new SceneFrame(camera, width, height, renderTime, lighting, teamColor);
        if (particleRenderer != null) {
            particleRenderer.renderGround(camera, width, height);
        }
        if (currentModel != null) {
            currentModel.render(frame);
        }
        // Particles leave no depth behind, so they come last
        if (particleRenderer != null) {
            particleRenderer.render(frame);
        }
        // Whoever draws something over the picture gets filled triangles
        RenderStates.setWireframe(false);
        RenderStates.reset();
    }

    /**
     * Waits until all shaders and textures are loaded, for pictures that have to be complete at once. Do not call it
     * while the user interface is running.
     */
    public void finishLoading() {
        if (currentModel != null) {
            currentModel.getMeshes().forEach(mesh -> mesh.getMaterial().waitUntilLoaded());
        }
        if (particleRenderer != null) {
            particleRenderer.getMaterials().forEach(Material::waitUntilLoaded);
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
     * Cleanup renderer resources. Shaders and textures other viewers use stay.
     */
    public void cleanup() {
        if (currentModel != null) {
            currentModel.cleanup();
            currentModel = null;
        }
        if (particleRenderer != null) {
            particleRenderer.cleanup();
            particleRenderer = null;
        }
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

    /**
     * Moves the bones of the model.
     *
     * @param pose returns the transform of a bone relative to the model, {@code null} for the pose of the file
     */
    public void setPose(IntFunction<Matrix4f> pose) {
        if (currentModel != null) {
            currentModel.setPose(pose);
        }
    }

    /**
     * Sets the colour of the player, which effects such as MeshBumpColorize mix in.
     *
     * @param red, green, blue 0 to 1
     */
    public void setTeamColor(float red, float green, float blue) {
        teamColor = new Vector4f(red, green, blue, 1f);
    }

    /**
     * Uses the team colour of the materials again.
     */
    public void clearTeamColor() {
        teamColor = null;
    }

    /**
     * Draws edges instead of filled triangles.
     */
    public void setWireframe(boolean wireframe) {
        this.wireframe = wireframe;
    }

    /**
     * Sets the colour behind everything. Without it, the clear colour of OpenGL is used as it is.
     */
    public void setBackgroundColor(float red, float green, float blue) {
        backgroundColor = new Vector4f(red, green, blue, 1f);
    }

    /**
     * The sun, the two fill lights and the ambient light. Changes show up in the next picture.
     */
    public FxLighting getLighting() {
        return lighting;
    }
}
