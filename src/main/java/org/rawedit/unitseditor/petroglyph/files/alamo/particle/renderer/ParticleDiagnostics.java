package org.rawedit.unitseditor.petroglyph.files.alamo.particle.renderer;

import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;

import java.util.Objects;

/**
 * Diagnostic tool to identify common particle rendering issues.
 */
public class ParticleDiagnostics {

    public static class DiagnosticResult {
        public boolean hasEmitters;
        public boolean hasValidSpawnRate;
        public boolean hasReasonableLifetime;
        public boolean hasPropertyGroups;
        public boolean hasTracks;
        public boolean hasVisibleAlpha;
        public boolean hasVisibleScale;
        public String[] issues;

        public boolean isLikelyToRender() {
            return hasEmitters && hasValidSpawnRate && hasReasonableLifetime &&
                    hasPropertyGroups && hasTracks && hasVisibleAlpha && hasVisibleScale;
        }
    }

    /**
     * Runs diagnostics on a particle file to identify why it might not be rendering.
     */
    public static DiagnosticResult diagnose(ParticleFile file) {
        DiagnosticResult result = new DiagnosticResult();
        java.util.List<String> issues = new java.util.ArrayList<>();

        // Check 1: Has emitters?
        result.hasEmitters = file.getEmitterCount() > 0;
        if (!result.hasEmitters) {
            issues.add("No emitters in particle file");
            result.issues = issues.toArray(new String[0]);
            return result;
        }

        // Check each emitter
        for (ParticleEmitter emitter : file.getEmitters()) {
            EmitterProperties props = emitter.getProperties();

            // Check 2: Valid spawn rate?
            if (props.isInBursts()) {
                result.hasValidSpawnRate = props.getNumParticlesPerBurst() > 0;
                if (!result.hasValidSpawnRate) {
                    issues.add("Emitter '" + emitter.getName() + "': numParticlesPerBurst is 0");
                }
            } else {
                result.hasValidSpawnRate = props.getNumParticlesPerSecond() > 0;
                if (!result.hasValidSpawnRate) {
                    issues.add("Emitter '" + emitter.getName() + "': numParticlesPerSecond is 0");
                }
            }

            // Check 3: Reasonable lifetime?
            result.hasReasonableLifetime = props.getLifetime() > 0.01f;
            if (!result.hasReasonableLifetime) {
                issues.add("Emitter '" + emitter.getName() + "': lifetime too short (" +
                        props.getLifetime() + "s)");
            }

            // Check 4: Has property groups?
            result.hasPropertyGroups = emitter.getPropertyGroups() != null;
            if (!result.hasPropertyGroups) {
                issues.add("Emitter '" + emitter.getName() + "': missing property groups");
            }

            // Check 5: Has tracks?
            result.hasTracks = emitter.getTracks() != null;
            if (!result.hasTracks) {
                issues.add("Emitter '" + emitter.getName() + "': missing tracks");
            } else {
                // Check 6: Alpha track visible?
                int alphaFirst = Objects.requireNonNullElse(emitter.getTracks().getAlpha().getFirstKey(), 0);
                int alphaLast = Objects.requireNonNullElse(emitter.getTracks().getAlpha().getLastKey(), 0);
                float alphaAverage = emitter.getTracks().getAlpha().getKeyframes().stream()
                        .map(Keyframe::getValue)
                        .reduce(0, Integer::sum) / (float) emitter.getTracks().getAlpha().getKeyframes().size();
                result.hasVisibleAlpha = (alphaFirst & 0xFF) > 0 || (alphaLast & 0xFF) > 0 || alphaAverage > 0f;
                if (!result.hasVisibleAlpha) {
                    issues.add("Emitter '%s': alpha track too low (first=%d last=%d average=%f)".formatted(
                            emitter.getName(), alphaFirst & 0xFF, alphaLast & 0xFF, alphaAverage
                    ));
                }

                // Check 7: Scale reasonable?
                float scaleFirst = Objects.requireNonNullElse(emitter.getTracks().getScale().getFirstKey(), 0f);
                float scaleLast = Objects.requireNonNullElse(emitter.getTracks().getScale().getLastKey(), 0f);
                float scaleAverage = emitter.getTracks().getScale().getKeyframes().stream()
                        .map(Keyframe::getValue)
                        .reduce(0f, Float::sum) / emitter.getTracks().getAlpha().getKeyframes().size();
                result.hasVisibleScale = scaleFirst > 0f || scaleLast > 0f || scaleAverage > 0f;
                if (!result.hasVisibleScale) {
                    issues.add("Emitter '%s': scale too small (first=%f last=%f average=%f)".formatted(
                            emitter.getName(), scaleFirst, scaleLast, scaleAverage
                    ));
                }
            }
        }

        result.issues = issues.toArray(new String[0]);
        return result;
    }

    /**
     * Prints diagnostic report to console.
     */
    public static void printReport(ParticleFile file) {
        DiagnosticResult result = diagnose(file);

        System.out.println("=== Particle Diagnostics ===");
        System.out.println("File: " + file.getName());
        System.out.println("Emitters: " + file.getEmitterCount());
        System.out.println();
        System.out.println("Checks:");
        System.out.println("  [" + (result.hasEmitters ? "✓" : "✗") + "] Has emitters");
        System.out.println("  [" + (result.hasValidSpawnRate ? "✓" : "✗") + "] Valid spawn rate");
        System.out.println("  [" + (result.hasReasonableLifetime ? "✓" : "✗") + "] Reasonable lifetime");
        System.out.println("  [" + (result.hasPropertyGroups ? "✓" : "✗") + "] Has property groups");
        System.out.println("  [" + (result.hasTracks ? "✓" : "✗") + "] Has tracks");
        System.out.println("  [" + (result.hasVisibleAlpha ? "✓" : "✗") + "] Visible alpha");
        System.out.println("  [" + (result.hasVisibleScale ? "✓" : "✗") + "] Visible scale");
        System.out.println();
        System.out.println("Result: " + (result.isLikelyToRender() ?
                "LIKELY TO RENDER ✓" : "UNLIKELY TO RENDER ✗"));

        if (result.issues.length > 0) {
            System.out.println();
            System.out.println("Issues found:");
            for (String issue : result.issues) {
                System.out.println("  - " + issue);
            }
        }
    }
}