package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.EmitterConnections;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Moves the particles of a system that stands still at the origin, in the space of the game (Z up).
 * <p>
 * An emitter that another one names as its birth or death emitter does not run on its own: it runs for every living
 * particle of the other one, or bursts once where such a particle dies.
 */
final class ParticleSimulation {

    /**
     * One particle.
     */
    static final class Particle {
        final Vector3f position;
        final Vector3f velocity;
        /** Constant speed away from the place of the emitter. */
        final Vector3f radialVelocity;
        final Vector4f colorAdd;
        final float lifetime;
        final float scale;
        final float spin;
        float rotation;
        float age;
        float sortKey;

        private Particle(Vector3f position, Vector3f velocity, Vector3f radialVelocity, Vector4f colorAdd,
                         float lifetime, float scale, float spin) {
            this.position = position;
            this.velocity = velocity;
            this.radialVelocity = radialVelocity;
            this.colorAdd = colorAdd;
            this.lifetime = lifetime;
            this.scale = scale;
            this.spin = spin;
        }

        boolean isDead() {
            return age >= lifetime;
        }

        Vector3f getTotalVelocity(EmitterProperties props) {
            boolean frozen = props.getFreezeTime() > 0f && age >= props.getFreezeTime();
            return frozen ? new Vector3f() : new Vector3f(velocity).add(radialVelocity);
        }
    }

    /** One run of an emitter. */
    private static final class Emission {
        final int emitter;
        final Particle parent;
        final Vector3f point;
        final boolean oneBurst;
        float elapsed;
        float fraction;
        int bursts;
        boolean finished;

        Emission(int emitter, Particle parent, Vector3f point, boolean oneBurst) {
            this.emitter = emitter;
            this.parent = parent;
            this.point = point;
            this.oneBurst = oneBurst;
        }
    }

    private static final float MAX_STEP = 1f / 30f;
    /** A longer pause, e.g. of a hidden window, is not caught up. */
    private static final float MAX_CATCH_UP = 1f;
    private static final float MAX_SKIP_TIME = 30f;
    private static final int MAX_PARTICLES = 50_000;
    private static final int MAX_EMISSIONS = 10_000;

    private final List<ParticleEmitter> emitters;
    private final Set<ParticleEmitter> hidden;
    private final List<List<Particle>> particles = new ArrayList<>();
    private final Random random = new Random();
    private List<Emission> emissions = new ArrayList<>();
    private int count;

    ParticleSimulation(ParticleFile file, Set<ParticleEmitter> hidden) {
        this.emitters = List.copyOf(file.getEmitters());
        this.hidden = hidden;
        reset();
    }

    void reset() {
        particles.clear();
        emitters.forEach(emitter -> particles.add(new ArrayList<>()));
        emissions.clear();
        count = 0;

        boolean[] linked = new boolean[emitters.size()];
        float skip = 0f;
        for (ParticleEmitter emitter : emitters) {
            for (int target : new int[]{emitter.getConnections().getBirthEmitterIndex(),
                    emitter.getConnections().getDeathEmitterIndex()}) {
                if (target >= 0 && target < linked.length) {
                    linked[target] = true;
                }
            }
            skip = Math.max(skip, Math.min(emitter.getProperties().getSkipTime(), MAX_SKIP_TIME));
        }
        for (int i = 0; i < linked.length; i++) {
            if (!linked[i]) {
                Emission emission = new Emission(i, null, null, false);
                // All skip times end together, so the shorter ones start later
                emission.elapsed = Math.min(emitters.get(i).getProperties().getSkipTime(), MAX_SKIP_TIME) - skip;
                emissions.add(emission);
            }
        }
        for (float done = 0f; done < skip; done += MAX_STEP) {
            step(Math.min(MAX_STEP, skip - done));
        }
    }

    List<Particle> getParticles(int emitter) {
        return particles.get(emitter);
    }

    int getParticleCount() {
        return count;
    }

    void update(float seconds) {
        float left = Math.min(seconds, MAX_CATCH_UP);
        while (left > 1e-6f) {
            float step = Math.min(left, MAX_STEP);
            step(step);
            left -= step;
        }
    }

    /**
     * Runs a system for a moment and returns the sphere nearly all of its particles stay in: centre and radius, or
     * {@code null} if there are none.
     */
    static float[] estimateBounds(ParticleFile file) {
        ParticleSimulation trial = new ParticleSimulation(file, Set.of());
        List<List<Float>> places = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < 8; i++) {
            trial.update(0.25f);
            for (int e = 0; e < trial.emitters.size(); e++) {
                for (Particle particle : trial.particles.get(e)) {
                    float t = Math.min(particle.age / particle.lifetime, 1f);
                    float size = Math.abs(trial.emitters.get(e).getTracks().getScale().evaluate(t)) * 0.5f;
                    for (int axis = 0; axis < 3; axis++) {
                        places.get(axis).add(particle.position.get(axis) - size);
                        places.get(axis).add(particle.position.get(axis) + size);
                    }
                }
            }
        }
        if (places.getFirst().isEmpty()) {
            return null;
        }
        // A few particles that fly far away do not count
        float[] result = new float[4];
        for (int axis = 0; axis < 3; axis++) {
            List<Float> values = places.get(axis);
            values.sort(null);
            float min = values.get(values.size() * 3 / 100);
            float max = values.get(values.size() - 1 - values.size() * 3 / 100);
            result[axis] = (min + max) * 0.5f;
            result[3] = Math.max(result[3], (max - min) * 0.5f);
        }
        return result;
    }

    private void step(float seconds) {
        count = 0;
        for (int i = 0; i < emitters.size(); i++) {
            ParticleEmitter emitter = emitters.get(i);
            List<Particle> living = particles.get(i);
            if (!hidden.contains(emitter)) {
                living.removeIf(particle -> {
                    move(particle, emitter, seconds);
                    if (particle.isDead()) {
                        die(particle, emitter);
                        return true;
                    }
                    return false;
                });
            }
            count += living.size();
        }

        List<Emission> current = emissions;
        emissions = new ArrayList<>();
        for (Emission emission : current) {
            if (!hidden.contains(emitters.get(emission.emitter))) {
                emit(emission, seconds);
            }
            boolean orphan = emission.parent != null && emission.parent.isDead();
            if (!emission.finished && !orphan) {
                emissions.add(emission);
            }
        }
    }

    private void move(Particle particle, ParticleEmitter emitter, float seconds) {
        EmitterProperties props = emitter.getProperties();
        float moving = seconds;
        if (props.getFreezeTime() > 0f) {
            moving = Math.clamp(props.getFreezeTime() - particle.age, 0f, seconds);
        }
        particle.age += seconds;
        if (moving <= 0f) {
            return;
        }
        Vector3f acceleration = new Vector3f(props.getAcceleration()).sub(0f, 0f, props.getGravity());
        if (props.getOutwardAcceleration() != 0f && particle.position.lengthSquared() > 1e-6f) {
            acceleration.add(new Vector3f(particle.position).normalize(props.getOutwardAcceleration()));
        }
        particle.velocity.add(acceleration.mul(moving));
        particle.position.add(new Vector3f(particle.velocity).add(particle.radialVelocity).mul(moving));
        if (!props.isRandomizedRotationDirection()) {
            float t = Math.min(particle.age / particle.lifetime, 1f);
            particle.rotation += emitter.getTracks().getRotationSpeed().evaluate(t) * particle.spin * moving;
        }
    }

    private void die(Particle particle, ParticleEmitter emitter) {
        EmitterConnections connections = emitter.getConnections();
        int target = connections.getDeathEmitterIndex();
        // Only an emitter that works in bursts reacts
        if (target >= 0 && target < emitters.size() && emitters.get(target).getProperties().isInBursts()) {
            addEmission(new Emission(target, null, new Vector3f(particle.position), true));
        }
    }

    private void addEmission(Emission emission) {
        if (emissions.size() < MAX_EMISSIONS) {
            emissions.add(emission);
        }
    }

    private void emit(Emission emission, float seconds) {
        EmitterProperties props = emitters.get(emission.emitter).getProperties();
        float previous = emission.elapsed;
        emission.elapsed += seconds;
        float delay = Math.max(props.getInitialDelay(), 0f);
        if (emission.elapsed < delay) {
            return;
        }
        if (props.isInBursts()) {
            float interval = Math.max(props.getBurstDelay(), 1e-3f);
            int limit = emission.oneBurst ? 1 : props.getNumBursts();
            while (emission.elapsed >= delay + emission.bursts * interval
                    && (limit <= 0 || emission.bursts < limit)) {
                float age = emission.elapsed - (delay + emission.bursts * interval);
                for (int i = 0; i < props.getNumParticlesPerBurst(); i++) {
                    spawn(emission, Math.min(age, seconds));
                }
                emission.bursts++;
            }
            emission.finished = limit > 0 && emission.bursts >= limit;
            return;
        }
        float rate = props.getNumParticlesPerSecond();
        emission.fraction += rate * (emission.elapsed - Math.max(previous, delay));
        while (emission.fraction >= 1f) {
            emission.fraction -= 1f;
            // Each particle was born at its own moment of the step
            spawn(emission, Math.min(emission.fraction / rate, seconds));
        }
    }

    private void spawn(Emission emission, float age) {
        if (count >= MAX_PARTICLES) {
            return;
        }
        ParticleEmitter emitter = emitters.get(emission.emitter);
        EmitterProperties props = emitter.getProperties();
        Vector3f origin = emission.parent != null ? emission.parent.position
                : emission.point != null ? emission.point : new Vector3f();

        Vector3f offset = sample(emitter.getPropertyGroups().getPosition());
        Vector3f velocity = sample(emitter.getPropertyGroups().getInitialSpeed());
        Vector3f radial = new Vector3f();
        // The property was read as a vector once, but only its first number belongs to it
        float radialSpeed = props.getInwardSpeed() == null ? 0f : props.getInwardSpeed().x();
        if (radialSpeed != 0f && offset.lengthSquared() > 1e-6f) {
            radial.set(offset).normalize().mul(radialSpeed);
        }

        float lifetime = Math.max(props.getLifetime() * (1f - props.getRandomizedLifetime() * random.nextFloat()),
                1e-4f);
        float scale = 1f + (random.nextFloat() - 0.5f) * props.getRandomizedScale();
        float spin = props.getRotationDirection() != 0 && random.nextBoolean() ? -1f : 1f;
        Vector4f limit = props.getRandomizedColor() == null ? new Vector4f() : props.getRandomizedColor();
        float grey = random.nextFloat() * limit.x();
        Vector4f add = props.isRandomizedIsGrayscale() ? new Vector4f(grey)
                : new Vector4f(grey, random.nextFloat() * limit.y(), random.nextFloat() * limit.z(),
                random.nextFloat() * limit.w());

        Particle particle = new Particle(offset.add(origin), velocity, radial, add, lifetime, scale, spin);
        if (props.isRandomizedRotationDirection()) {
            // The rotation speed is the middle of the random angles instead
            float speed = emitter.getTracks().getRotationSpeed().evaluate(0f);
            if (speed > 0f) {
                float variance = Math.abs(props.getRandomizedRotation()) / speed;
                float middle = speed - (float) Math.floor(speed);
                particle.rotation = middle * (1f + variance * (random.nextFloat() * 2f - 1f)) * spin;
            }
        }
        if (age > 0f) {
            particle.age = Math.min(age, lifetime * 0.999f);
            particle.position.add(new Vector3f(velocity).add(radial).mul(particle.age));
        }
        particles.get(emission.emitter).add(particle);
        count++;

        int birth = emitter.getConnections().getBirthEmitterIndex();
        if (birth >= 0 && birth < emitters.size()) {
            addEmission(new Emission(birth, particle, null, false));
        }
    }

    private static Vector3f sample(PropertyGroup group) {
        return group == null ? new Vector3f() : new Vector3f(group.generateValue());
    }

    /**
     * Returns the speed at which the tail of a particle has its full length.
     */
    static float getTailSpeed(ParticleEmitter emitter) {
        EmitterProperties props = emitter.getProperties();
        if (props.isUseEmitterSpeedMult()) {
            return 1000f;
        }
        float speed = 0f;
        for (int i = 0; i < 64; i++) {
            speed = Math.max(speed, sample(emitter.getPropertyGroups().getInitialSpeed()).length());
        }
        return Math.max(speed + props.getGravity() + props.getAcceleration().length(), 1e-3f);
    }
}
