package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.BlendMode;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Material;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.RenderStates;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.SceneFrame;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderLibrary;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderProgram;
import org.rawedit.unitseditor.petroglyph.files.fx.FxShader.Attribute;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import static org.lwjgl.opengl.GL33.*;

/**
 * Renders particle systems the way the engine does: every particle is a quad in the space of the game (Z up), drawn
 * with the engine effect ({@code Engine/Prim...}) its emitter names. The system itself stands still at the origin.
 */
public class ParticleRenderer {

    /** The effects of the shader numbers of an emitter. */
    private static final String[] EFFECTS = {"PrimOpaque", "PrimAdditive", "PrimAlpha", "PrimModulate",
            "PrimDepthSpriteAdditive", "PrimDepthSpriteAlpha", "PrimDepthSpriteModulate", "PrimDiffuseAlpha",
            "StencilDarken", "StencilDarkenFinalBlur", "PrimHeat", "PrimParticleBumpAlpha", "PrimDecalBumpAlpha",
            "PrimAlphaScanlines"};
    private static final int SHADER_HEAT = 10;

    /** position(3) + normal(3) + texture coordinates(2) + color(4) */
    private static final int FLOATS_PER_VERTEX = 12;
    private static final int VERTICES_PER_QUAD = 4;

    /**
     * The emitters of the file with what is needed to draw their particles.
     */
    private static final class EmitterState {
        final ParticleEmitter emitter;
        List<ParticleSimulation.Particle> particles = List.of();
        Material material;
        String materialKey = "";

        EmitterState(ParticleEmitter emitter) {
            this.emitter = emitter;
        }

        /** Loads the material again if the shader or a texture was changed. */
        void updateMaterial() {
            int shader = emitter.getProperties().getShader();
            String effect = "Engine/" + (shader >= 0 && shader < EFFECTS.length ? EFFECTS[shader] : EFFECTS[1]);
            String key = effect + '|' + emitter.getColorTexture() + '|' + emitter.getBumpDepthTexture();
            if (key.equals(materialKey)) {
                return;
            }
            materialKey = key;
            MaterialInfo info = new MaterialInfo();
            info.setShaderName(effect + ".fx");
            // The effects of the engine name no textures, the emitter's two lie in the first two samplers
            if (emitter.getColorTexture() != null) {
                info.materialProperties.put(Material.REGISTER_PREFIX + 0, emitter.getColorTexture());
            }
            if (emitter.getBumpDepthTexture() != null) {
                info.materialProperties.put(Material.REGISTER_PREFIX + 1, emitter.getBumpDepthTexture());
            }
            Material previous = material;
            material = new Material(info, true);
            if (previous != null) {
                previous.release();
            }
        }
    }

    private final ParticleFile file;
    private final List<EmitterState> emitters = new ArrayList<>();
    private final Set<ParticleEmitter> hiddenEmitters = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ParticleSimulation simulation;
    private final GroundPlane groundPlane;

    private final int vao;
    private final int vbo;
    private final int ebo;
    private int indexedQuads = 0;
    private FloatBuffer vertices = BufferUtils.createFloatBuffer(0);

    private double elapsedTime = 0.0;
    private boolean paused = false;
    private boolean showGroundPlane = false;

    public ParticleRenderer(ParticleFile particleFile) {
        file = particleFile;
        for (ParticleEmitter emitter : particleFile.getEmitters()) {
            EmitterState state = new EmitterState(emitter);
            state.updateMaterial();
            emitters.add(state);
        }
        simulation = new ParticleSimulation(particleFile, hiddenEmitters);

        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        ebo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        attribute(Attribute.POSITION0, 3, 0);
        attribute(Attribute.NORMAL0, 3, 3);
        attribute(Attribute.TEXCOORD0, 2, 6);
        attribute(Attribute.COLOR0, 4, 8);
        glBindVertexArray(0);

        groundPlane = new GroundPlane();
    }

    private static void attribute(Attribute attribute, int components, int offset) {
        glEnableVertexAttribArray(attribute.ordinal());
        glVertexAttribPointer(attribute.ordinal(), components, GL_FLOAT, false, FLOATS_PER_VERTEX * Float.BYTES,
                (long) offset * Float.BYTES);
    }

    public void update(double deltaTime) {
        if (paused) return;

        elapsedTime += deltaTime;
        simulation.update((float) deltaTime);
    }

    /**
     * Renders the ground, if it is switched on.
     */
    public void renderGround(Camera camera, int width, int height) {
        if (showGroundPlane) {
            groundPlane.render(camera, width, height);
        }
    }

    /**
     * Renders all particles, emitter by emitter in the order of the file.
     */
    public void render(SceneFrame frame) {
        frame.setObject(new Matrix4f());
        for (int i = 0; i < emitters.size(); i++) {
            EmitterState state = emitters.get(i);
            EmitterProperties props = state.emitter.getProperties();
            state.particles = simulation.getParticles(i);
            state.updateMaterial();
            // Heat particles distort the finished picture, which is not available here
            boolean heat = props.isHeatParticle() || props.getShader() == SHADER_HEAT;
            if (state.particles.isEmpty() || heat || hiddenEmitters.contains(state.emitter)
                    || !state.material.prepare()) {
                continue;
            }
            draw(state, frame);
        }
        RenderStates.reset();
    }

    private void draw(EmitterState state, SceneFrame frame) {
        List<ParticleSimulation.Particle> particles = state.particles;
        if (isSorted(state.emitter.getProperties())) {
            Vector3f eye = frame.getEye();
            particles = new ArrayList<>(particles);
            for (ParticleSimulation.Particle particle : particles) {
                particle.sortKey = particle.position.distanceSquared(eye);
            }
            particles.sort((a, b) -> Float.compare(b.sortKey, a.sortKey));
        }

        int size = particles.size() * VERTICES_PER_QUAD * FLOATS_PER_VERTEX;
        if (vertices.capacity() < size) {
            vertices = BufferUtils.createFloatBuffer(size * 2);
        }
        vertices.clear();
        ParticleQuads quads = new ParticleQuads(state.emitter, frame, vertices);
        particles.forEach(quads::add);
        vertices.flip();

        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STREAM_DRAW);
        reserveIndices(particles.size());

        int indices = particles.size() * 6;
        boolean noDepthTest = state.emitter.getProperties().isNoDepthTest();
        Runnable draw = () -> {
            if (noDepthTest) {
                glDisable(GL_DEPTH_TEST);
            }
            glDrawElements(GL_TRIANGLES, indices, GL_UNSIGNED_INT, 0);
        };
        if (state.material.usesEffect()) {
            state.material.draw(frame, new Matrix4f(), true, draw);
        } else {
            drawBuiltIn(state, frame, draw);
        }
        glBindVertexArray(0);
    }

    private static void drawBuiltIn(EmitterState state, SceneFrame frame, Runnable draw) {
        RenderStates.reset();
        BlendMode.ofIndex(state.emitter.getProperties().getShader()).applyOpenGL();
        glDepthMask(false);
        ShaderProgram shader = ShaderLibrary.getShader("Particle.fx");
        shader.bind();
        frame.applyTo(shader, new Matrix4f());
        List<Integer> textures = state.material.getTextureIDs(Material.REGISTER_PREFIX + 0);
        shader.setUniform("useTexture", !textures.isEmpty());
        shader.setUniform("particleTexture", 0);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, textures.isEmpty() ? 0 : textures.getFirst());
        draw.run();
        shader.unbind();
        glDisable(GL_BLEND);
        glDepthMask(true);
    }

    /** Blending that depends on the order: opaque, alpha, alpha with depth and bump. */
    private static boolean isSorted(EmitterProperties props) {
        return !props.isNoDepthTest() && switch (props.getShader()) {
            case 0, 2, 5, 7, 11, 13 -> true;
            default -> false;
        };
    }

    /** All quads share the same indices: top left, bottom left, top right, bottom right. */
    private void reserveIndices(int quads) {
        if (quads <= indexedQuads) {
            return;
        }
        indexedQuads = Math.max(quads, Math.max(256, indexedQuads * 2));
        int[] indices = new int[indexedQuads * 6];
        for (int i = 0; i < indexedQuads; i++) {
            int first = i * VERTICES_PER_QUAD;
            int[] quad = {first, first + 1, first + 2, first + 2, first + 1, first + 3};
            System.arraycopy(quad, 0, indices, i * 6, 6);
        }
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);
    }

    /**
     * Starts the system again.
     */
    public void reset() {
        elapsedTime = 0.0;
        simulation.reset();
    }

    public void pause() {
        this.paused = true;
    }

    public void resume() {
        this.paused = false;
    }

    public boolean isPaused() {
        return paused;
    }

    public int getActiveParticleCount() {
        return simulation.getParticleCount();
    }

    public int getEmitterCount() {
        return emitters.size();
    }

    public double getElapsedTime() {
        return elapsedTime;
    }

    public void setShowGroundPlane(boolean show) {
        this.showGroundPlane = show;
    }

    public boolean isShowGroundPlane() {
        return showGroundPlane;
    }

    public void hideEmitter(ParticleEmitter emitter) {
        hiddenEmitters.add(emitter);
    }

    public void showEmitter(ParticleEmitter emitter) {
        hiddenEmitters.remove(emitter);
    }

    /**
     * Returns roughly the space the particles need in the first two seconds: centre and radius of a sphere in the space
     * of the game, or {@code null} if there are none.
     */
    public static float[] estimateBounds(ParticleFile file) {
        return ParticleSimulation.estimateBounds(file);
    }

    public List<Material> getMaterials() {
        return emitters.stream().map(state -> state.material).toList();
    }

    public void cleanup() {
        emitters.forEach(state -> state.material.release());
        emitters.clear();

        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        glDeleteBuffers(ebo);
        groundPlane.cleanup();
    }
}
