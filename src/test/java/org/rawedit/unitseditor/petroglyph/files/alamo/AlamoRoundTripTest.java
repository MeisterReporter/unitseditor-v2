package org.rawedit.unitseditor.petroglyph.files.alamo;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationChannel;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;

import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reads every Alamo file there is and writes it back. See {@link GameFiles} for where they come from.
 */
class AlamoRoundTripTest {

    @Test
    void modelsAndParticlesStayIdentical() throws Exception {
        int[] counts = new int[3];
        GameFiles.forEach(".alo", (name, bytes) -> {
            assertArrayEquals(bytes, AlamoChunkFile.parse(bytes).toBytes(), name);
            if (AlamoParser.isParticleFile(bytes)) {
                ParticleFile particle = new AlamoParser().parseParticle(bytes);
                assertArrayEquals(bytes, AlamoWriter.writeParticle(particle), name);
                counts[0]++;
                return;
            }
            AlamoObjectFile model;
            try {
                model = new AlamoParser().parseModel(bytes);
            } catch (IOException e) {
                System.out.println("Not a model: " + name + ": " + e.getMessage());
                counts[2]++;
                return;
            }
            assertArrayEquals(bytes, AlamoWriter.writeModel(model), name);
            counts[1]++;
        });
        System.out.printf("%d particle systems, %d models, %d unreadable%n", counts[0], counts[1], counts[2]);
        assertTrue(counts[2] <= 1, "Unreadable files: " + counts[2]);
    }

    @Test
    void animationsStayIdentical() throws Exception {
        int[] counts = new int[2];
        GameFiles.forEach(".ala", (name, bytes) -> {
            assertArrayEquals(bytes, AlamoChunkFile.parse(bytes).toBytes(), name);
            AlamoAnimation animation = AlamoAnimationParser.parse(bytes);
            assertArrayEquals(bytes, AlamoAnimationWriter.write(animation), name);
            counts[animation.isSharedLayout() ? 1 : 0]++;
        });
        System.out.printf("%d animations in the EaW layout, %d in the FoC layout%n", counts[0], counts[1]);
    }

    /**
     * Bounding boxes are given in the space of the vertices, so they show whether the vertices are read correctly.
     */
    @Test
    void verticesLieWithinTheBounds() throws Exception {
        int[] counts = new int[2];
        GameFiles.forEach(".alo", (name, bytes) -> {
            if (AlamoParser.isParticleFile(bytes) || name.contains("Coruscant_Backdrop2")) return;
            for (MeshChunk mesh : new AlamoParser().parseModel(bytes).getMeshChunks()) {
                counts[0]++;
                float size = 1;
                for (int i = 0; i < 3; i++) size += mesh.getBoundsMax()[i] - mesh.getBoundsMin()[i];
                if (!isWithin(mesh, size * 0.01f)) counts[1]++;
            }
        });
        System.out.printf("%d of %d meshes leave their bounds%n", counts[1], counts[0]);
        assertTrue(counts[1] <= counts[0] * 0.02);
    }

    private static boolean isWithin(MeshChunk mesh, float tolerance) {
        for (SubMeshChunk subMesh : mesh.getMeshes()) {
            for (int v = 0; v < subMesh.getVertexCount(); v++) {
                for (int i = 0; i < 3; i++) {
                    float value = subMesh.getVertexData().getFloat(v * subMesh.getStride() + i * 4);
                    if (value < mesh.getBoundsMin()[i] - tolerance || value > mesh.getBoundsMax()[i] + tolerance) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Changes the last frame of every fifth animation, within and outside of the range of the track, and expects
     * everything else to stay. Undoing the change has to give the old bytes.
     */
    @Test
    void animationEditsChangeOnlyTheEditedValue() throws Exception {
        int[] counter = new int[2];
        GameFiles.forEach(".ala", (name, bytes) -> {
            if (counter[0]++ % 5 != 0) return;
            AlamoAnimation animation = AlamoAnimationParser.parse(bytes);
            if (animation.getTracks().isEmpty() || animation.getFrameCount() == 0) return;
            counter[1]++;
            int last = animation.getFrameCount() - 1;
            int index = counter[1] % animation.getTracks().size();
            AnimationTrack track = animation.getTracks().get(index);
            AnimationChannel translation = track.getTranslation().copy();
            AnimationChannel rotation = track.getRotation().copy();

            track.getTranslation().setAnimated(true);
            track.getTranslation().set(last, 1000, -2000, 3.5f);
            track.getRotation().setAnimated(true);
            track.getRotation().set(last, 0, 0, (float) Math.sqrt(0.5), (float) Math.sqrt(0.5));
            track.getVisibility().set(last, false, animation.getFrameCount());

            AlamoAnimation read = AlamoAnimationParser.parse(AlamoAnimationWriter.write(animation));
            assertEquals(animation.getTracks().size(), read.getTracks().size());
            for (int i = 0; i < read.getTracks().size(); i++) {
                AnimationTrack expected = animation.getTracks().get(i);
                AnimationTrack actual = read.getTracks().get(i);
                assertEquals(expected.getBoneName(), actual.getBoneName());
                if (i != index) {
                    assertEquals(expected.getTranslation(), actual.getTranslation(), name);
                    assertEquals(expected.getRotation(), actual.getRotation(), name);
                    continue;
                }
                for (int frame = 0; frame <= last; frame++) {
                    // A step of the packed range is up to 3000 / 65535
                    assertArrayEquals(expected.getTranslation().get(frame), actual.getTranslation().get(frame), 0.1f,
                            name);
                    assertArrayEquals(expected.getRotation().get(frame), actual.getRotation().get(frame), 0.0002f,
                            name);
                    assertEquals(expected.getVisibility().get(frame), actual.getVisibility().get(frame));
                }
                assertFalse(actual.getVisibility().get(last));
            }

            // Back to a single value, which needs the structure to change the other way
            if (last > 0) {
                read.getTracks().get(index).getTranslation().setAnimated(false);
                read.getTracks().get(index).getRotation().setAnimated(false);
                AlamoAnimation still = AlamoAnimationParser.parse(AlamoAnimationWriter.write(read));
                assertFalse(still.getTracks().get(index).getTranslation().isAnimated());
                assertFalse(still.getTracks().get(index).getRotation().isAnimated());
                assertArrayEquals(read.getTracks().get(index).getTranslation().get(0),
                        still.getTracks().get(index).getTranslation().get(0));
            }

            AlamoAnimation untouched = AlamoAnimationParser.parse(bytes);
            track.getTranslation().restore(translation);
            track.getRotation().restore(rotation);
            track.getVisibility().restore(untouched.getTracks().get(index).getVisibility());
            assertArrayEquals(bytes, AlamoAnimationWriter.write(animation), name);
        });
        System.out.println(counter[1] + " animations edited");
    }

    /**
     * Adds an emitter and changes a property, and expects the old bytes after both were undone.
     */
    @Test
    void particleEditsAreUndoable() throws Exception {
        GameFiles.forEach(".alo", (name, bytes) -> {
            if (!AlamoParser.isParticleFile(bytes)) return;
            ParticleFile particle = new AlamoParser().parseParticle(bytes);
            if (particle.getEmitterCount() < 2) return;
            var first = particle.getEmitters().getFirst();
            var copy = first.copy();
            particle.insertEmitter(1, copy);
            Vector3f acceleration = first.getProperties().getAcceleration();
            first.getProperties().setAcceleration(new Vector3f(1, 2, 3));
            ParticleFile read = new AlamoParser().parseParticle(AlamoWriter.writeParticle(particle));
            assertEquals(particle.getEmitterCount(), read.getEmitterCount());
            assertEquals(new Vector3f(1, 2, 3), read.getEmitters().getFirst().getProperties().getAcceleration());
            assertEquals(2, read.getEmitters().get(2).getProperties().getIndex());

            first.getProperties().setAcceleration(acceleration);
            particle.removeEmitter(copy);
            assertTrue(Arrays.equals(bytes, AlamoWriter.writeParticle(particle)), name);
        });
    }
}
