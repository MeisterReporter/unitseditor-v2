package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;

/**
 * Debug utilities for particle rendering troubleshooting.
 */
public class ParticleDebugger {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Prints comprehensive debug information about a particle file.
     */
    public static void debugParticleFile(ParticleFile file) {
        log.message("=== Particle File Debug ===");
        log.message("Name: " + file.getName());
        log.message("Emitters: " + file.getEmitterCount());
        log.message("Persist: " + file.isPersist());
        
        for (int i = 0; i < file.getEmitters().size(); i++) {
            debugEmitter(file.getEmitters().get(i), i);
        }
    }

    /**
     * Prints debug information about a single emitter.
     */
    public static void debugEmitter(ParticleEmitter emitter, int index) {
        log.message("--- Emitter " + index + " ---");
        log.message("  Name: " + emitter.getName());
        log.message("  Color Texture: " + emitter.getColorTexture());
        
        EmitterProperties props = emitter.getProperties();
        log.message("  Initial Delay: " + props.getInitialDelay());
        log.message("  Lifetime: " + props.getLifetime());
        log.message("  In Bursts: " + props.isInBursts());
        
        if (props.isInBursts()) {
            log.message("    Particles per Burst: " + props.getNumParticlesPerBurst());
            log.message("    Num Bursts: " + props.getNumBursts());
            log.message("    Burst Delay: " + props.getBurstDelay());
        } else {
            log.message("    Particles/Second: " + props.getNumParticlesPerSecond());
        }
        
        // Check property groups
        if (emitter.getPropertyGroups().getPosition() != null) {
            log.message("  Position Group: " + emitter.getPropertyGroups().getPosition().getType());
        } else {
            log.message("  Position Group: NULL");
        }
        
        if (emitter.getPropertyGroups().getInitialSpeed() != null) {
            log.message("  Speed Group: " + emitter.getPropertyGroups().getInitialSpeed().getType());
        } else {
            log.message("  Speed Group: NULL");
        }
        
        // Check tracks
        log.message("  Red Track: first=" + (emitter.getTracks().getRed().getFirstKey() & 0xFF) + 
                   " last=" + (emitter.getTracks().getRed().getLastKey() & 0xFF));
        log.message("  Alpha Track: first=" + (emitter.getTracks().getAlpha().getFirstKey() & 0xFF) + 
                   " last=" + (emitter.getTracks().getAlpha().getLastKey() & 0xFF));
        log.message("  Scale Track: first=" + emitter.getTracks().getScale().getFirstKey() + 
                   " last=" + emitter.getTracks().getScale().getLastKey());
    }

    /**
     * Logs current rendering state for debugging.
     */
    public static void debugRenderState(ParticleRenderer renderer) {
        log.message("=== Particle Renderer State ===");
        log.message("Elapsed Time: " + renderer.getElapsedTime());
        log.message("Paused: " + renderer.isPaused());
        log.message("Active Particle Count: " + renderer.getActiveParticleCount());
    }
}