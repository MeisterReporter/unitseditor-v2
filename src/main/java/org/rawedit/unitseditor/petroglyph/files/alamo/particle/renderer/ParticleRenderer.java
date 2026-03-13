package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.EmitterConnections;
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
import static org.lwjgl.opengl.GL33.*;

/**
 * Renders particle systems using OpenGL point sprites. Integrates with the existing ModelRenderer infrastructure
 * (Camera, ShaderProgram). Simulates particles based on emitter properties and animation tracks.
 */
public class ParticleRenderer {

    private static final int FLOATS_PER_INSTANCE = 10; // position(3) + color(4) + size(1) + texIndex(1) + rotation(1)

    private final ParticleFile particleFile;
    private final List<EmitterInstance> emitterInstances;
    private final List<EmitterInstance> emitterForNextTick;
    private final List<ParticleEmitter> hiddenEmitters;
    private final ShaderProgram shader;
    private final GroundPlane groundPlane;
    private final ParticleRenderTest renderTest;

    // Shared quad geometry for all particles
    private int quadVAO, quadVBO, quadEBO;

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
        this.emitterForNextTick = new ArrayList<>();
        this.hiddenEmitters = new ArrayList<>();
        this.shader = particleShader;
        this.renderTest = new ParticleRenderTest(particleShader);

        createQuadGeometry();
        initializeEmitters();

        this.groundPlane = new GroundPlane();
    }

    /**
     * Creates a shared quad that will be instanced for each particle. Quad corners: (-1,-1), (1,-1), (1,1), (-1,1)
     */
    private void createQuadGeometry() {
        // Quad vertices with corner offsets
        float[] vertices = {
                // x, y (corner offset)
                -1.0f, -1.0f,  // Bottom-left
                1.0f, -1.0f,  // Bottom-right
                1.0f, 1.0f,  // Top-right
                -1.0f, 1.0f   // Top-left
        };

        int[] indices = {
                0, 1, 2,  // First triangle
                0, 2, 3   // Second triangle
        };

        quadVAO = glGenVertexArrays();
        quadVBO = glGenBuffers();
        quadEBO = glGenBuffers();

        glBindVertexArray(quadVAO);

        // Vertex buffer - corner offsets
        glBindBuffer(GL_ARRAY_BUFFER, quadVBO);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);

        // Vertex offset attribute (location 4) - NOT instanced, per-vertex
        glEnableVertexAttribArray(4);
        glVertexAttribPointer(4, 2, GL_FLOAT, false, 2 * Float.BYTES, 0);
        glVertexAttribDivisor(4, 0);  // 0 = per-vertex, not per-instance!

        // Element buffer
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, quadEBO);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);

        glBindVertexArray(0);
    }

    private void initializeEmitters() {
        // Find parented Emitters
        List<Integer> parentedEmitters = new ArrayList<>();
        for (ParticleEmitter emitter : particleFile.getEmitters()) {
            int birth = emitter.getConnections().getBirthEmitterIndex();
            int death = emitter.getConnections().getDeathEmitterIndex();
            if (birth >= 0 && !parentedEmitters.contains(birth)) parentedEmitters.add(birth);
            if (death >= 0 && !parentedEmitters.contains(death)) parentedEmitters.add(death);
        }
        // Add Initial Emitters
        for (int i = 0; i < particleFile.getEmitters().size(); i++) {
            ParticleEmitter emitter = particleFile.getEmitters().get(i);
            if (!parentedEmitters.contains(i)) {
                emitterInstances.add(new EmitterInstance(emitter));
            }
        }
    }

    public void update(double deltaTime) {
        if (paused) return;

        elapsedTime += deltaTime;

        for (EmitterInstance instance : emitterInstances) {
            if (hiddenEmitters.contains(instance.emitter)) continue; // Skip hidden emitters
            instance.update(deltaTime, elapsedTime);
        }
        if (!emitterForNextTick.isEmpty()) {
            emitterInstances.addAll(emitterForNextTick);
            emitterForNextTick.clear();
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

        Matrix4f projection = new Matrix4f().perspective(
                (float) Math.toRadians(45.0f),
                (float) width / height,
                0.1f,
                10000.0f
        );

        Matrix4f view = camera.getViewMatrix();
        Matrix4f model = new Matrix4f().identity();

        glDepthMask(false);

        shader.bind();
        shader.setUniform("projection", projection);
        shader.setUniform("view", view);
        shader.setUniform("model", model);
        shader.setUniform("lightPos", lightPos);
        shader.setUniform("lightColor", lightColor);

        // Extract camera position for depth sorting
        float camX = -(view.m00() * view.m30() + view.m01() * view.m31() + view.m02() * view.m32());
        float camY = -(view.m10() * view.m30() + view.m11() * view.m31() + view.m12() * view.m32());
        float camZ = -(view.m20() * view.m30() + view.m21() * view.m31() + view.m22() * view.m32());

        // Collect ALL particles from ALL emitters
        List<RenderableParticle> allParticles = new ArrayList<>();
        for (EmitterInstance instance : emitterInstances) {
            if (hiddenEmitters.contains(instance.emitter)) continue; // Skip hidden emitters
            for (Particle particle : instance.particles) {
                RenderableParticle rp = new RenderableParticle(particle, instance);

                // Calculate distance squared
                float dx = particle.position.x() - camX;
                float dy = particle.position.y() - camY;
                float dz = particle.position.z() - camZ;
                rp.distanceSquared = dx * dx + dy * dy + dz * dz;

                allParticles.add(rp);
            }
        }

        // Global sort: furthest particles first (back-to-front)
        Collections.sort(allParticles);

        // Render particles grouped by emitter for efficiency
        // We'll batch consecutive particles from the same emitter
        EmitterInstance currentEmitter = null;
        List<Particle> batch = new ArrayList<>();

        for (RenderableParticle rp : allParticles) {
            if (rp.emitter != currentEmitter) {
                // Flush previous batch
                if (currentEmitter != null && !batch.isEmpty()) {
                    currentEmitter.renderBatch(batch);
                    batch.clear();
                }
                currentEmitter = rp.emitter;
            }
            batch.add(rp.particle);
        }

        // Flush final batch
        if (currentEmitter != null) {
            currentEmitter.renderBatch(batch);
        }

        if (test) renderTest.render(camera, width, height);

        shader.unbind();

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

    public void hideEmitter(ParticleEmitter emitter) {
        hiddenEmitters.add(emitter);
    }

    public void showEmitter(ParticleEmitter emitter) {
        hiddenEmitters.remove(emitter);
    }

    public void cleanup() {
        for (EmitterInstance instance : emitterInstances) {
            instance.dispose();
        }
        emitterInstances.clear();

        glDeleteVertexArrays(quadVAO);
        glDeleteBuffers(quadVBO);
        glDeleteBuffers(quadEBO);

        if (groundPlane != null) {
            groundPlane.cleanup();
        }
    }

    /**
     * Manages a single emitter's particle pool with instanced rendering.
     */
    private class EmitterInstance {
        private final ParticleEmitter emitter;
        private final Particle parent;
        private final List<Particle> particles;
        private final int maxParticles;

        private double timeSinceLastSpawn = 0.0;
        private double timeSinceLastBurst = 0.0;
        private int burstCount = 0;

        private int emitterVAO;  // This emitter's VAO (combines shared quad + instance data)
        private int instanceVBO;  // Per-instance data buffer
        private FloatBuffer instanceBuffer;
        private int textureId = 0;
        private boolean hasTexture = false;

        public EmitterInstance(ParticleEmitter emitter) {
            this(null, emitter);
        }

        public EmitterInstance(Particle parent, ParticleEmitter emitter) {
            this.parent = parent;
            this.emitter = emitter;
            this.particles = new ArrayList<>();

            EmitterProperties props = emitter.getProperties();
            int particlesPerSecond = props.getNumParticlesPerSecond();
            float lifetime = props.getLifetime();

            this.maxParticles = Math.max(1000, (int) (particlesPerSecond * lifetime * 2));

            setupInstanceBuffer();
            loadTexture();
        }

        private void loadTexture() {
            String textureName = emitter.getColorTexture();
            if (textureName != null && !textureName.isEmpty()) {
                File textureFile = TextureLoader.findTextureFile(textureName, Instance.project.data());
                if (textureFile != null && textureFile.exists()) {
                    textureId = TextureLoader.loadTexture(textureFile);
                    hasTexture = true;
                }
            }
        }

        private void setupInstanceBuffer() {
            // Create this emitter's own VAO
            emitterVAO = glGenVertexArrays();
            instanceVBO = glGenBuffers();

            glBindVertexArray(emitterVAO);

            // Copy quad geometry setup from shared quad
            glBindBuffer(GL_ARRAY_BUFFER, quadVBO);
            glEnableVertexAttribArray(4);
            glVertexAttribPointer(4, 2, GL_FLOAT, false, 2 * Float.BYTES, 0);
            glVertexAttribDivisor(4, 0);  // Per-vertex

            // Copy element buffer binding
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, quadEBO);

            // Now setup instance attributes
            glBindBuffer(GL_ARRAY_BUFFER, instanceVBO);

            int stride = FLOATS_PER_INSTANCE * Float.BYTES;

            // Position (location 0) - instanced
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0);
            glVertexAttribDivisor(0, 1);

            // Color (location 1) - instanced
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 4, GL_FLOAT, false, stride, 3 * Float.BYTES);
            glVertexAttribDivisor(1, 1);

            // Size (location 2) - instanced
            glEnableVertexAttribArray(2);
            glVertexAttribPointer(2, 1, GL_FLOAT, false, stride, 7 * Float.BYTES);
            glVertexAttribDivisor(2, 1);

            // Texture index (location 3) - instanced
            glEnableVertexAttribArray(3);
            glVertexAttribPointer(3, 1, GL_FLOAT, false, stride, 8 * Float.BYTES);
            glVertexAttribDivisor(3, 1);

            // Rotation (location 4) - instanced
            glEnableVertexAttribArray(5);
            glVertexAttribPointer(5, 1, GL_FLOAT, false, stride, 9 * Float.BYTES);
            glVertexAttribDivisor(5, 1);

            glBindVertexArray(0);
            glBindBuffer(GL_ARRAY_BUFFER, 0);
        }

        public void update(double deltaTime, double elapsedTime) {
            EmitterProperties props = emitter.getProperties();

            boolean isParentDead = parent != null && parent.isDead();

            if (elapsedTime < props.getInitialDelay()) {
                return;
            }

            // Only spawn if the parent is not dead or the particle has no parent
            if (!isParentDead) {
                if (props.isInBursts()) {
                    spawnBurstParticles(deltaTime);
                } else {
                    spawnContinuousParticles(deltaTime);
                }
            }

            EmitterConnections connections = emitter.getConnections();
            Iterator<Particle> iterator = particles.iterator();
            while (iterator.hasNext()) {
                Particle particle = iterator.next();
                particle.update(deltaTime, emitter.getTracks(), props);

                if (particle.isDead()) {
                    if (connections.hasDeathEmitter()) {
                        ParticleEmitter emitter = particleFile.getEmitters().get(connections.getDeathEmitterIndex());
                        emitterForNextTick.add(new EmitterInstance(particle, emitter));
                    }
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

            if (props.getNumBursts() > 0 && burstCount >= props.getNumBursts()) {
                return;
            }

            timeSinceLastBurst += deltaTime;

            if (timeSinceLastBurst >= props.getBurstDelay()) {
                int numParticles = props.getNumParticlesPerBurst();
                for (int i = 0; i < numParticles && particles.size() < maxParticles; i++) {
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
            if (parent != null) position.add(parent.position);

            Vector3f velocity = groups.getInitialSpeed() != null
                    ? groups.getInitialSpeed().generateValue()
                    : new Vector3f();
            if (parent != null)
                velocity.add(new Vector3f(parent.velocity).mul(emitter.getProperties().getEmitterSpeedMult()));

            Vector3f inward = props.getInwardSpeed();
            float inwardSpeed = inward.length();
            velocity.add(new Vector3f(position).normalize().mul(inwardSpeed));

            float lifetime = props.getLifetime();
            if (props.getRandomizedLifetime() > 0) {
                float random = ThreadLocalRandom.current().nextFloat();
                lifetime *= (1.0f - props.getRandomizedLifetime() + random * props.getRandomizedLifetime());
            }

            float rotation = 0f;
            if (props.isRandomizedRotationDirection()) {
                float randomFactor = ThreadLocalRandom.current().nextFloat() * 2.0f - 1.0f;
                float range = props.getRandomizedRotation() * 360.0f;
                float angle = randomFactor * range;
                rotation = (float) Math.toRadians(angle);
            }

            Particle particle = new Particle(position, velocity, lifetime, rotation);

            Vector3f accel = props.getAcceleration();
            particle.acceleration.set(accel.x(), accel.y(), accel.z());
            particle.acceleration.sub(0, props.getGravity(), 0);

            particles.add(particle);

            EmitterConnections connections = emitter.getConnections();
            if (connections.hasBirthEmitter()) {
                ParticleEmitter emitter = particleFile.getEmitters().get(connections.getBirthEmitterIndex());
                emitterForNextTick.add(new EmitterInstance(particle, emitter));
            }
        }

        /**
         * Renders a specific batch of particles (for global sorting).
         */
        public void renderBatch(List<Particle> particleBatch) {
            if (particleBatch.isEmpty()) return;

            // Select the correct blend mode
            BlendMode blendMode = BlendMode.ofIndex(emitter.getProperties().getShader());
            blendMode.applyOpenGL();
            shader.setUniform("diffuseLighting", blendMode != BlendMode.ADDITIVE);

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

            // Upload particle data
            int floatsPerInstance = FLOATS_PER_INSTANCE;
            if (instanceBuffer == null || instanceBuffer.capacity() < particleBatch.size() * floatsPerInstance) {
                instanceBuffer = BufferUtils.createFloatBuffer(maxParticles * floatsPerInstance);
            }
            instanceBuffer.clear();

            for (Particle particle : particleBatch) {
                Vector3f pos = particle.position;
                // Position - Swizzle XYZ -> X-ZY
                instanceBuffer.put(pos.x()).put(-pos.z()).put(pos.y());
                // Color
                instanceBuffer.put(particle.color[0]).put(particle.color[1])
                        .put(particle.color[2]).put(particle.color[3]);
                // Size
                instanceBuffer.put(particle.scale);
                // Texture Index
                instanceBuffer.put(particle.textureIndex);
                // Rotation (radians)
                instanceBuffer.put(particle.rotation);
            }
            instanceBuffer.flip();

            glBindBuffer(GL_ARRAY_BUFFER, instanceVBO);
            glBufferData(GL_ARRAY_BUFFER, instanceBuffer, GL_DYNAMIC_DRAW);

            // Bind this emitter's VAO and draw
            glBindVertexArray(emitterVAO);
            glDrawElementsInstanced(GL_TRIANGLES, 6, GL_UNSIGNED_INT, 0, particleBatch.size());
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
            glDeleteVertexArrays(emitterVAO);
            glDeleteBuffers(instanceVBO);
        }
    }

    /**
     * Single particle instance with physics and track-based animation.
     */
    private static class Particle {
        private final Vector3f position;
        private final Vector3f velocity;
        private final Vector3f acceleration;

        private float[] color = new float[4];
        private float scale;
        private float textureIndex;
        private float rotation;

        private final float lifetime;
        private float age = 0.0f;

        public Particle(Vector3f position, Vector3f velocity, float lifetime, float initialRotation) {
            this.position = new Vector3f(position.x(), position.y(), position.z());
            this.velocity = new Vector3f(velocity.x(), velocity.y(), velocity.z());
            this.acceleration = new Vector3f();
            this.lifetime = lifetime;
            this.color = new float[]{1, 1, 1, 1};
            this.scale = 1.0f;
            this.rotation = initialRotation;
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
            textureIndex = tracks.getTextureIndex().evaluate(t) % props.getNumTextureElements();
            float rotationSpeed = tracks.getRotationSpeed().evaluate(t);
            rotation += (float) (Math.toRadians(rotationSpeed) * dt);

            if (props.getRandomizedScale() > 0) {
                scale *= (1.0f + props.getRandomizedScale());
            }
        }

        public boolean isDead() {
            return age >= lifetime;
        }
    }

    /**
     * Wrapper for particles across all emitters for global depth sorting.
     */
    private static class RenderableParticle implements Comparable<RenderableParticle> {
        private final Particle particle;
        private final EmitterInstance emitter;
        private float distanceSquared;

        public RenderableParticle(Particle particle, EmitterInstance emitter) {
            this.particle = particle;
            this.emitter = emitter;
        }

        @Override
        public int compareTo(RenderableParticle other) {
            return Float.compare(other.distanceSquared, this.distanceSquared); // Furthest first
        }
    }
}