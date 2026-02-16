package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.BlendMode;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroupSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.Camera;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.ShaderProgram;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.TextureLoader;

import java.io.File;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL32.*;

/**
 * Renders particle systems using OpenGL point sprites. Integrates with the existing ModelRenderer infrastructure
 * (Camera, ShaderProgram). Simulates particles based on emitter properties and animation tracks.
 */
public class ParticleRenderer {

    private static final int FLOATS_PER_VERTEX = 9;

    private final ParticleFile particleFile;
    private final List<EmitterInstance> emitterInstances;
    private ShaderProgram shader;
    private GroundPlane groundPlane;
    private ParticleRenderTest renderTest;

    private double elapsedTime = 0.0;
    private boolean paused = false;
    private boolean showGroundPlane = false;
    private boolean test = false;

    private Vector3f lightPos;
    private Vector3f lightColor;

    /**
     * Creates a particle renderer with a shader loaded from ShaderLibrary.
     */
    public ParticleRenderer(ParticleFile particleFile, ShaderProgram particleShader) {
        this.particleFile = particleFile;
        this.emitterInstances = new ArrayList<>();
        this.shader = particleShader;
        this.renderTest = new ParticleRenderTest(particleShader);

        initializeEmitters();

        this.groundPlane = new GroundPlane();
    }

    private void initializeEmitters() {
        for (ParticleEmitter emitter : particleFile.getEmitters()) {
            emitterInstances.add(new EmitterInstance(emitter));
        }
    }

    public void update(double deltaTime) {
        if (paused) return;

        elapsedTime += deltaTime;

        for (EmitterInstance instance : emitterInstances) {
            instance.update(deltaTime, elapsedTime);
        }
    }

    /**
     * Renders all particles using the provided camera. Matches ModelRenderer's render pattern.
     */
    public void render(Camera camera, int width, int height) {
        if (showGroundPlane) {
            groundPlane.render(camera, width, height);
        }

        if (emitterInstances.isEmpty()) return;

        // Projection matrix (matching ModelRenderer)
        Matrix4f projection = new Matrix4f().perspective(
                (float) Math.toRadians(45.0f),
                (float) width / height,
                0.1f,
                10000.0f
        );

        Matrix4f view = camera.getViewMatrix();
        Matrix4f model = new Matrix4f().identity();

        glDepthMask(false);
        glEnable(GL_PROGRAM_POINT_SIZE);

        shader.bind();
        shader.setUniform("projection", projection);
        shader.setUniform("view", view);
        shader.setUniform("model", model);
        shader.setUniform("lightPos", lightPos);
        shader.setUniform("lightColor", lightColor);

        for (EmitterInstance instance : emitterInstances) {
            instance.render();
        }
        if (test) renderTest.render(camera, width, height);

        shader.unbind();

        glDisable(GL_PROGRAM_POINT_SIZE);
        glDepthMask(true);
        glDisable(GL_BLEND);
    }

    public void reset() {
        elapsedTime = 0.0;
        for (EmitterInstance instance : emitterInstances) {
            instance.reset();
        }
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
        int total = 0;
        for (EmitterInstance instance : emitterInstances) {
            total += instance.getParticleCount();
        }
        return total;
    }

    public int getEmitterCount() {
        return emitterInstances.size();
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

    public boolean isTest() {
        return test;
    }

    public void setTest(boolean test) {
        this.test = test;
    }

    public void setLightPos(Vector3f lightPos) {
        this.lightPos = lightPos;
    }

    public void setLightColor(Vector3f lightColor) {
        this.lightColor = lightColor;
    }

    public void cleanup() {
        for (EmitterInstance instance : emitterInstances) {
            instance.dispose();
        }
        emitterInstances.clear();

        if (groundPlane != null) {
            groundPlane.cleanup();
        }
    }

    /**
     * Manages a single emitter's particle pool and spawning logic.
     */
    private class EmitterInstance {
        private final ParticleEmitter emitter;
        private final List<Particle> particles;
        private final int maxParticles;

        private double timeSinceLastSpawn = 0.0;
        private double timeSinceLastBurst = 0.0;
        private int burstCount = 0;

        private int vao, vbo;
        private FloatBuffer vertexBuffer;
        private int textureId = 0;
        private boolean hasTexture = false;

        public EmitterInstance(ParticleEmitter emitter) {
            this.emitter = emitter;
            this.particles = new ArrayList<>();

            EmitterProperties props = emitter.getProperties();
            int particlesPerSecond = props.getNumParticlesPerSecond();
            float lifetime = props.getLifetime();

            this.maxParticles = Math.max(1000, (int) (particlesPerSecond * lifetime * 2));

            setupBuffers();
            loadTexture();
        }

        private void loadTexture() {
            String textureName = emitter.getColorTexture();
            if (textureName != null && !textureName.isEmpty()) {
                Instance.project.data();
                File textureFile = TextureLoader.findTextureFile(textureName, Instance.project.data());
                if (textureFile != null && textureFile.exists()) {
                    textureId = TextureLoader.loadTexture(textureFile);
                    hasTexture = true;
                }
            }
        }

        private void setupBuffers() {
            vao = glGenVertexArrays();
            vbo = glGenBuffers();

            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);

            // Position (3) + Color (4) + Size (1) = 8 floats per vertex
            int stride = FLOATS_PER_VERTEX * Float.BYTES;

            // Position attribute (location 0)
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0);

            // Color attribute (location 1)
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 4, GL_FLOAT, false, stride, 3 * Float.BYTES);

            // Size attribute (location 2)
            glEnableVertexAttribArray(2);
            glVertexAttribPointer(2, 1, GL_FLOAT, false, stride, 7 * Float.BYTES);

            // Texture Index attribute (location 3)
            glEnableVertexAttribArray(3);
            glVertexAttribPointer(3, 1, GL_FLOAT, false, stride, 8 * Float.BYTES);

            glBindBuffer(GL_ARRAY_BUFFER, 0);
            glBindVertexArray(0);
        }

        public void update(double deltaTime, double elapsedTime) {
            EmitterProperties props = emitter.getProperties();

            if (elapsedTime < props.getInitialDelay()) {
                return;
            }

            if (props.isInBursts()) {
                spawnBurstParticles(deltaTime);
            } else {
                spawnContinuousParticles(deltaTime);
            }

            Iterator<Particle> iterator = particles.iterator();
            while (iterator.hasNext()) {
                Particle particle = iterator.next();
                particle.update(deltaTime, emitter.getTracks(), props);

                if (particle.isDead()) {
                    iterator.remove();
                }
            }
        }

        private void spawnContinuousParticles(double deltaTime) {
            EmitterProperties props = emitter.getProperties();
            int particlesPerSecond = props.getNumParticlesPerSecond();

            if (particlesPerSecond <= 0) return;

            timeSinceLastSpawn += deltaTime;
            double spawnInterval = 1.0 / particlesPerSecond;

            while (timeSinceLastSpawn >= spawnInterval && particles.size() < maxParticles) {
                spawnParticle();
                timeSinceLastSpawn -= spawnInterval;
            }
        }

        private void spawnBurstParticles(double deltaTime) {
            EmitterProperties props = emitter.getProperties();

            int maxBursts = props.getNumBursts();
            if (maxBursts > 0 && burstCount >= maxBursts) {
                return;
            }

            timeSinceLastBurst += deltaTime;

            if (timeSinceLastBurst >= props.getBurstDelay()) {
                int particlesPerBurst = props.getNumParticlesPerBurst();

                for (int i = 0; i < particlesPerBurst && particles.size() < maxParticles; i++) {
                    spawnParticle();
                }

                burstCount++;
                timeSinceLastBurst = 0.0;
            }
        }

        private void spawnParticle() {
            PropertyGroupSet groups = emitter.getPropertyGroups();
            EmitterProperties props = emitter.getProperties();

            Vector3f position = groups.getPosition() != null
                    ? groups.getPosition().generateValue()
                    : new Vector3f();
            position.mul(0.01f);

            Vector3f velocity = groups.getInitialSpeed() != null
                    ? groups.getInitialSpeed().generateValue()
                    : new Vector3f();

            Vector3f inward = props.getInwardSpeed();
            velocity.add(inward.x, inward.y, inward.z);

            float lifetime = props.getLifetime();
            if (props.getRandomizedLifetime() > 0) {
                float random = ThreadLocalRandom.current().nextFloat();
                lifetime *= (1.0f - props.getRandomizedLifetime() + random * props.getRandomizedLifetime());
            }

            Particle particle = new Particle(position, velocity, lifetime);

            Vector3f accel = props.getAcceleration();
            particle.acceleration.set(accel.x(), accel.y(), accel.z());
            particle.acceleration.sub(0, props.getGravity(), 0);

            particles.add(particle);
        }

        public void render() {
            if (particles.isEmpty()) return;

            // Select the correct blend mode
            BlendMode blendMode = BlendMode.ofIndex(emitter.getProperties().getShader());
            blendMode.applyOpenGL();

            // Bind texture if available
            if (hasTexture) {
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, textureId);
                shader.setUniform("particleTexture", 0);
                shader.setUniform("useTexture", true);
                int numTexElements = emitter.getProperties().getNumTextureElements();
                int tilesPerRow = (int) Math.ceil(Math.sqrt(numTexElements));
                shader.setUniform("tilesX", tilesPerRow);
                shader.setUniform("tilesY", tilesPerRow);
            } else {
                shader.setUniform("useTexture", false);
                shader.setUniform("tilesX", 1);
                shader.setUniform("tilesY", 1);
            }

            int floatsPerParticle = FLOATS_PER_VERTEX;
            if (vertexBuffer == null || vertexBuffer.capacity() < particles.size() * floatsPerParticle) {
                vertexBuffer = org.lwjgl.BufferUtils.createFloatBuffer(maxParticles * floatsPerParticle);
            }
            vertexBuffer.clear();

            for (Particle particle : particles) {
                Vector3f pos = particle.position;
                // Position - Swizzle XYZ -> X-ZY
                vertexBuffer.put(pos.x()).put(-pos.z()).put(pos.y());
                // Color
                vertexBuffer.put(particle.color[0]).put(particle.color[1])
                        .put(particle.color[2]).put(particle.color[3]);
                // Size
                vertexBuffer.put(particle.scale);

                // Texture Index
                vertexBuffer.put(particle.textureIndex);
            }
            vertexBuffer.flip();

            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, vertexBuffer, GL_DYNAMIC_DRAW);

            glBindVertexArray(vao);
            glDrawArrays(GL_POINTS, 0, particles.size());
            glBindVertexArray(0);
        }

        public void reset() {
            particles.clear();
            timeSinceLastSpawn = 0.0;
            timeSinceLastBurst = 0.0;
            burstCount = 0;
        }

        public int getParticleCount() {
            return particles.size();
        }

        public void dispose() {
            glDeleteVertexArrays(vao);
            glDeleteBuffers(vbo);
        }
    }

    /**
     * Single particle instance with physics and track-based animation.
     */
    private static class Particle {
        Vector3f position;
        Vector3f velocity;
        Vector3f acceleration;

        float[] color = new float[4];
        float scale;
        float textureIndex;

        float lifetime;
        float age = 0.0f;

        public Particle(Vector3f position, Vector3f velocity, float lifetime) {
            this.position = new Vector3f(position.x(), position.y(), position.z());
            this.velocity = new Vector3f(velocity.x(), velocity.y(), velocity.z());
            this.acceleration = new Vector3f();
            this.lifetime = lifetime;
            this.color = new float[]{1, 1, 1, 1};
            this.scale = 1.0f;
        }

        public void update(double deltaTime, TrackSet tracks, EmitterProperties props) {
            age += (float) deltaTime;

            float dt = (float) deltaTime;

            velocity.add(acceleration.x * dt, acceleration.y * dt, acceleration.z * dt);

            position.add(velocity.x * dt, velocity.y * dt, velocity.z * dt);

            float t = Math.min(age / lifetime, 1.0f);

            int r = tracks.getRed().evaluate(t);
            int g = tracks.getGreen().evaluate(t);
            int b = tracks.getBlue().evaluate(t);
            int a = tracks.getAlpha().evaluate(t);

            color[0] = (r & 0xFF) / 255.0f;
            color[1] = (g & 0xFF) / 255.0f;
            color[2] = (b & 0xFF) / 255.0f;
            color[3] = (a & 0xFF) / 255.0f;

            scale = tracks.getScale().evaluate(t);
            textureIndex = tracks.getTextureIndex().evaluate(t);

            if (props.getRandomizedScale() > 0) {
                scale *= (1.0f + props.getRandomizedScale());
            }
        }

        public boolean isDead() {
            return age >= lifetime;
        }
    }
}