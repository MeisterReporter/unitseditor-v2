package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.SceneFrame;

import java.nio.FloatBuffer;

/**
 * Writes the quads of the particles of one emitter.
 */
final class ParticleQuads {

    private final EmitterProperties props;
    private final TrackSet tracks;
    private final SceneFrame frame;
    private final FloatBuffer target;

    private final Vector3f axisX;
    private final Vector3f axisY;
    private final Vector3f normal;
    private final int cells;
    private final float halfSize;
    private final float tailSpeed;

    ParticleQuads(ParticleEmitter emitter, SceneFrame frame, FloatBuffer target) {
        this.props = emitter.getProperties();
        this.tracks = emitter.getTracks();
        this.frame = frame;
        this.target = target;
        // Not billboarded: the particles lie in the ground plane of the system
        axisX = props.isNotBillboarded() ? new Vector3f(1, 0, 0) : frame.getRight();
        axisY = props.isNotBillboarded() ? new Vector3f(0, 1, 0) : frame.getUp();
        normal = new Vector3f(axisX).cross(axisY).normalize();
        cells = Math.max(1, (int) Math.round(Math.sqrt(props.getNumTextureElements())));
        // The largest random scale gives the size of the track
        halfSize = 0.5f / (1f + props.getRandomizedScale() * 0.5f);
        tailSpeed = props.isHasTail() ? ParticleSimulation.getTailSpeed(emitter) : 1f;
    }

    void add(ParticleSimulation.Particle particle) {
        float t = particle.age / particle.lifetime;
        float size = tracks.getScale().evaluate(t) * halfSize * particle.scale;
        Vector4f add = particle.colorAdd;
        float red = channel(tracks.getRed().evaluate(t), add.x);
        float green = channel(tracks.getGreen().evaluate(t), add.y);
        float blue = channel(tracks.getBlue().evaluate(t), add.z);
        float alpha = channel(tracks.getAlpha().evaluate(t), add.w);

        int cell = Math.clamp(Math.round(tracks.getTextureIndex().evaluate(t)), 0, cells * cells - 1);
        float cellSize = 1f / cells;
        float u = cell % cells * cellSize;
        float v = cell / cells * cellSize;

        Vector3f[] corners = props.isHasTail() ? tailCorners(particle, size) : corners(particle, size);
        for (int i = 0; i < 4; i++) {
            target.put(corners[i].x).put(corners[i].y).put(corners[i].z);
            target.put(normal.x).put(normal.y).put(normal.z);
            target.put(u + (i >> 1) * cellSize).put(v + (i & 1) * cellSize);
            target.put(red).put(green).put(blue).put(alpha);
        }
    }

    private static float channel(int track, float add) {
        return Math.clamp((track & 0xFF) / 255f + add, 0f, 1f);
    }

    /** Top left, bottom left, top right, bottom right. */
    private Vector3f[] corners(ParticleSimulation.Particle particle, float size) {
        // The rotation counts full turns
        double angle = particle.rotation * 2 * Math.PI;
        float cosine = (float) Math.cos(angle) * size;
        float sine = (float) Math.sin(angle) * size;
        Vector3f x = new Vector3f(axisX).mul(cosine).add(new Vector3f(axisY).mul(sine));
        Vector3f y = new Vector3f(axisY).mul(cosine).sub(new Vector3f(axisX).mul(sine));
        Vector3f p = particle.position;
        return new Vector3f[]{
                new Vector3f(p).sub(x).add(y), new Vector3f(p).sub(x).sub(y),
                new Vector3f(p).add(x).add(y), new Vector3f(p).add(x).sub(y)
        };
    }

    /** A kite in the plane of the picture that is stretched against the motion on screen. */
    private Vector3f[] tailCorners(ParticleSimulation.Particle particle, float size) {
        Vector3f right = frame.getRight();
        Vector3f up = frame.getUp();
        Vector3f back = new Vector3f(right).cross(up);
        Vector3f p = particle.position;
        Vector3f relative = new Vector3f(p).sub(frame.getEye());
        Vector3f velocity = particle.getTotalVelocity(props);
        float x = relative.dot(right);
        float y = relative.dot(up);
        float z = relative.dot(back);
        float vx = velocity.dot(right);
        float vy = velocity.dot(up);
        float vz = velocity.dot(back);
        // The derivative of the perspective projection along the velocity
        float screenX = vx * -z + x * vz;
        float screenY = vy * -z + y * vz;
        float length = (float) Math.hypot(screenX, screenY);
        Vector3f tail = length > 1e-12f
                ? new Vector3f(right).mul(screenX).add(new Vector3f(up).mul(screenY)).mul(-1f / length)
                : new Vector3f(up).negate();
        Vector3f across = new Vector3f(back).cross(tail).mul(size);
        float stretch = 1f + props.getTailSize() * Math.min(1f, (float) Math.hypot(vx, vy) / tailSpeed);
        return new Vector3f[]{
                new Vector3f(tail).mul(size * stretch).add(p), new Vector3f(p).add(across),
                new Vector3f(p).sub(across), new Vector3f(tail).mul(-size).add(p)
        };
    }
}
