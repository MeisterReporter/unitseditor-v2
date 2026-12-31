package org.rawedit.unitseditor.petroglyph.files.alamo;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimation;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AlamoAnimationWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.ModelPose;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.LightChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialParameter;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.ProxyChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoMiniChunks;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.BoxPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CylinderPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.SpherePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.InterpolationType;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Edits files that are made up here, so it needs no game data.
 */
class AlamoEditTest {

    private static final int UNKNOWN_CHUNK = 0x7777;

    // ---------
    // Models --
    // ---------

    @Test
    void modelIsReadCompletely() throws IOException {
        AlamoObjectFile model = new AlamoParser().parseModel(createModel());
        assertEquals(2, model.getBones().size());
        Bone bone = model.getBones().get(1);
        assertEquals("B_Gun", bone.getName());
        assertEquals(0, bone.getParentIndex());
        assertEquals(10, bone.getX());
        assertEquals(20, bone.getY());
        assertEquals(30, bone.getZ());

        MeshChunk mesh = model.getMeshChunks().getFirst();
        assertEquals("Hull", mesh.getName());
        assertTrue(mesh.isVisible());
        assertEquals(1, mesh.getConstraintBoneIndex());
        assertEquals(3, mesh.getVertexCount());
        assertEquals(1, mesh.getTriangleCount());
        assertEquals("NoSuchShader.fx", mesh.getMeshes().getFirst().getMaterialInfo().getShaderName());
        assertEquals("W_Hull.tga",
                mesh.getMeshes().getFirst().getMaterialInfo().materialProperties.get("BaseTexture"));

        // The light comes first in the file, which shifts the object indices
        assertEquals(0, model.getLights().getFirst().getConstraintBoneIndex());
        assertEquals("p_engine", model.getProxies().getFirst().getName());
        assertEquals(1, model.getProxies().getFirst().getBoneIndex());
    }

    @Test
    void modelEditsSurviveSaving() throws IOException {
        byte[] original = createModel();
        AlamoObjectFile model = new AlamoParser().parseModel(original);
        MeshChunk mesh = model.getMeshChunks().getFirst();
        MaterialInfo material = mesh.getMeshes().getFirst().getMaterialInfo();
        LightChunk light = model.getLights().getFirst();

        mesh.setName("NewHull");
        mesh.setVisible(false);
        mesh.setCollision(true);
        mesh.setConstraintBoneIndex(0);
        material.setShaderName("MeshAlpha.fx");
        material.setParameterValue(material.getParameter("basetexture"), "Other.dds");
        material.removeParameter(material.getParameter("Shininess"));
        material.addParameter(new MaterialParameter(null, "Diffuse", MaterialParameter.Type.FLOAT4,
                new float[]{1, 2, 3, 4}));
        light.setIntensity(7);
        light.setConstraintBoneIndex(1);
        model.getProxies().getFirst().setHidden(true);
        model.getProxies().add(new ProxyChunk(null, "p_new", 0));
        Bone bone = new Bone("B_New", model);
        bone.setParentIndex(1);
        bone.setMatrix(Bone.matrixOf(new Vector3f(1, 2, 3), new Vector3f(10, 20, 30), new Vector3f(1, 1, 1)));
        model.getBones().add(bone);

        byte[] written = AlamoWriter.writeModel(model);
        AlamoObjectFile read = new AlamoParser().parseModel(written);
        MeshChunk readMesh = read.getMeshChunks().getFirst();
        assertEquals("NewHull", readMesh.getName());
        assertFalse(readMesh.isVisible());
        assertTrue(readMesh.hasCollision());
        assertEquals(0, readMesh.getConstraintBoneIndex());
        MaterialInfo readMaterial = readMesh.getMeshes().getFirst().getMaterialInfo();
        assertEquals("MeshAlpha.fx", readMaterial.getShaderName());
        assertEquals("Other.dds", readMaterial.getParameter("BaseTexture").getValue());
        assertNull(readMaterial.getParameter("Shininess"));
        assertArrayEquals(new float[]{1, 2, 3, 4}, (float[]) readMaterial.getParameter("Diffuse").getValue());
        assertEquals(7, read.getLights().getFirst().getIntensity());
        assertEquals(1, read.getLights().getFirst().getConstraintBoneIndex());
        assertTrue(read.getProxies().getFirst().isHidden());
        assertEquals("p_new", read.getProxies().get(1).getName());
        assertEquals(3, read.getBones().size());
        Vector3f rotation = read.getBones().get(2).getRotation();
        assertEquals(10, rotation.x(), 0.001);
        assertEquals(20, rotation.y(), 0.001);
        assertEquals(30, rotation.z(), 0.001);

        // The counts have to follow, and nobody may touch what we do not know
        AlamoChunkFile chunks = AlamoChunkFile.parse(written);
        assertEquals(3, chunks.getRoot(0x200).getChild(0x201).getInt(0));
        AlamoMiniChunks counts = AlamoMiniChunks.parse(chunks.getRoot(0x600).getChild(0x601).getData());
        assertEquals(2, counts.get(1).getInt(0));
        assertEquals(2, counts.get(4).getInt(0));
        assertArrayEquals(new byte[]{1, 2, 3}, chunks.getRoot(UNKNOWN_CHUNK).getData());

        // The model still refers to the original chunks
        assertArrayEquals(original, model.getChunks().toBytes());
    }

    @Test
    void rigidMeshFollowsItsBone() throws IOException {
        AlamoObjectFile model = new AlamoParser().parseModel(createModel());
        MeshChunk mesh = model.getMeshChunks().getFirst();
        float[] positions = new float[9];
        float[] normals = new float[9];
        new ModelPose(model).transform(mesh, mesh.getMeshes().getFirst(), positions, normals);
        assertArrayEquals(new float[]{10, 20, 30, 11, 20, 30, 10, 21, 30}, positions, 0.0001f);
        assertArrayEquals(new float[]{0, 0, 1, 0, 0, 1, 0, 0, 1}, normals, 0.0001f);
    }

    @Test
    void damagedFilesAreRefused() {
        byte[] model = createModel();
        assertThrows(IOException.class, () -> new AlamoParser().parseModel(new byte[0]));
        assertThrows(IOException.class, () -> new AlamoParser().parseModel(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9}));
        assertThrows(IOException.class, () -> new AlamoParser().parseParticle(model));
        assertThrows(IOException.class, () -> AlamoAnimationParser.parse(model));
    }

    // -------------------
    // Particle systems --
    // -------------------

    @Test
    void newParticleSystemSurvivesSaving() throws IOException {
        ParticleFile particle = new ParticleFile();
        particle.setName("p_test");
        particle.setPersist(true);
        ParticleEmitter first = new ParticleEmitter();
        first.setName("Fire");
        first.setColorTexture("fire.tga");
        first.getProperties().setLifetime(2);
        first.getProperties().setRadialSpeed(-5);
        first.getProperties().setSortParticles(true);
        first.getProperties().setRotationDirection((byte) 1);
        first.getPropertyGroups().setInitialSpeed(new SpherePropertyGroup(4, true));
        first.getPropertyGroups().setPosition(new CylinderPropertyGroup(3, 9, true));
        first.getPropertyGroups().setLifetimeRange(2, 0.5f);
        first.getTracks().getRed().addKeyframe(new Keyframe<>(0.5f, 200));
        first.getTracks().getScale().addKeyframe(new Keyframe<>(0.25f, 12.5f));
        first.getTracks().getScale().setInterpolation(InterpolationType.SMOOTH);
        particle.insertEmitter(0, first);
        particle.insertEmitter(1, new ParticleEmitter());
        first.getConnections().setDeathEmitterIndex(1);
        // Pushes the target one further
        particle.insertEmitter(1, first.copy());
        assertEquals(2, first.getConnections().getDeathEmitterIndex());

        ParticleFile read = new AlamoParser().parseParticle(AlamoWriter.writeParticle(particle));
        assertEquals("p_test", read.getName());
        assertTrue(read.isPersist());
        assertEquals(3, read.getEmitterCount());
        ParticleEmitter emitter = read.getEmitters().getFirst();
        assertEquals("Fire", emitter.getName());
        assertEquals("fire.tga", emitter.getColorTexture());
        assertEquals(-5, emitter.getProperties().getRadialSpeed());
        assertTrue(emitter.getProperties().isSortParticles());
        assertEquals(1, emitter.getProperties().getRotationDirection());
        assertEquals(4, ((SpherePropertyGroup) emitter.getPropertyGroups().getInitialSpeed()).getRadius());
        assertEquals(9, ((CylinderPropertyGroup) emitter.getPropertyGroups().getPosition()).getHeight());
        BoxPropertyGroup lifetime = (BoxPropertyGroup) emitter.getPropertyGroups().getLifetime();
        assertEquals(new Vector3f(1, 0, 0), lifetime.getMin());
        assertEquals(new Vector3f(2, 0, 0), lifetime.getMax());
        assertEquals(200, emitter.getTracks().getRed().getKeyframes().getFirst().getValue());
        assertEquals(12.5f, emitter.getTracks().getScale().getKeyframes().getFirst().getValue());
        assertEquals(InterpolationType.SMOOTH, emitter.getTracks().getScale().getInterpolation());
        assertEquals(2, emitter.getConnections().getDeathEmitterIndex());
        assertEquals(2, read.getEmitters().get(2).getProperties().getIndex());

        read.removeEmitter(read.getEmitters().get(2));
        assertFalse(emitter.getConnections().hasDeathEmitter());
    }

    @Test
    void tracksHaveNoGaps() {
        ParticleEmitter emitter = new ParticleEmitter();
        var scale = emitter.getTracks().getScale();
        scale.setFirstKey(0f);
        scale.setLastKey(10f);
        scale.addKeyframe(new Keyframe<>(0.5f, 4f));
        scale.addKeyframe(new Keyframe<>(0.5f, 8f));
        assertEquals(2f, scale.evaluate(0.25f), 0.0001f);
        // Exactly on two keys at once, the later one wins
        assertEquals(8f, scale.evaluate(0.5f), 0.0001f);
        assertEquals(9f, scale.evaluate(0.75f), 0.0001f);
        scale.setInterpolation(InterpolationType.STEP);
        assertEquals(0f, scale.evaluate(0.25f), 0.0001f);
        assertEquals(8f, scale.evaluate(0.99f), 0.0001f);
    }

    // -------------
    // Animations --
    // -------------

    @Test
    void bothAnimationLayoutsCanBeEdited() throws IOException {
        for (boolean shared : new boolean[]{false, true}) {
            byte[] original = createAnimation(shared);
            AlamoAnimation animation = AlamoAnimationParser.parse(original);
            assertEquals(shared, animation.isSharedLayout());
            assertEquals(3, animation.getFrameCount());
            assertEquals(2f / 30, animation.getDuration(), 0.0001f);
            var track = animation.getTracks().getFirst();
            assertArrayEquals(new float[]{1, 2, 3}, track.getTranslation().get(1));
            assertArrayEquals(original, AlamoAnimationWriter.write(animation));

            animation.setFramesPerSecond(15);
            track.getTranslation().setAnimated(true);
            track.getTranslation().set(1, 5, 2, 3);
            track.getRotation().setAnimated(true);
            track.getRotation().set(2, 1, 0, 0, 0);
            track.getVisibility().set(1, false, 3);
            AlamoAnimation read = AlamoAnimationParser.parse(AlamoAnimationWriter.write(animation));
            assertEquals(15, read.getFramesPerSecond());
            track = read.getTracks().getFirst();
            assertArrayEquals(new float[]{1, 2, 3}, track.getTranslation().get(0), 0.0001f);
            assertArrayEquals(new float[]{5, 2, 3}, track.getTranslation().get(1), 0.0001f);
            assertArrayEquals(new float[]{1, 0, 0, 0}, track.getRotation().get(2), 0.0001f);
            assertTrue(track.getVisibility().get(0));
            assertFalse(track.getVisibility().get(1));
            // Half way between the first two frames
            assertEquals(3, track.sample(0.5f, 3).m30(), 0.0001f);
            // The other bone stays as it was
            assertArrayEquals(new float[]{1, 2, 3}, read.getTracks().get(1).getTranslation().get(2));
        }
    }

    // --------------
    // Made up files --
    // --------------

    private static byte[] createModel() {
        AlamoChunkFile file = new AlamoChunkFile();
        file.getRoots().add(AlamoChunk.ofContainer(0x200,
                AlamoChunk.ofData(0x201, ints(128, 2)),
                AlamoChunk.ofContainer(0x202, AlamoChunk.ofString(0x203, "Root"), bone(-1, 0, 0, 0)),
                AlamoChunk.ofContainer(0x202, AlamoChunk.ofString(0x203, "B_Gun"), bone(0, 10, 20, 30))));
        file.getRoots().add(AlamoChunk.ofContainer(0x1300, AlamoChunk.ofString(0x1301, "Lamp"),
                AlamoChunk.ofData(0x1302, new byte[36])));

        ByteBuffer vertices = buffer(3 * 144);
        vertices.putFloat(144, 1).putFloat(2 * 144 + 4, 1);
        for (int i = 0; i < 3; i++) vertices.putFloat(i * 144 + 20, 1);
        file.getRoots().add(AlamoChunk.ofContainer(0x400,
                AlamoChunk.ofString(0x401, "Hull"),
                AlamoChunk.ofData(0x402, ints(128, 1)),
                AlamoChunk.ofContainer(0x10100,
                        AlamoChunk.ofString(0x10101, "NoSuchShader.fx"),
                        parameter(0x10103, "Shininess", AlamoMiniChunks.bytesOf(8f)),
                        parameter(0x10105, "BaseTexture", AlamoMiniChunks.bytesOf("W_Hull.tga"))),
                AlamoChunk.ofContainer(0x10000,
                        AlamoChunk.ofData(0x10001, ints(128, 3, 1)),
                        AlamoChunk.ofString(0x10002, "alD3dVertNU2"),
                        AlamoChunk.ofData(0x10007, vertices.array()),
                        AlamoChunk.ofData(0x10004, new byte[]{0, 0, 1, 0, 2, 0}))));
        file.getRoots().add(AlamoChunk.ofData(UNKNOWN_CHUNK, new byte[]{1, 2, 3}));
        file.getRoots().add(AlamoChunk.ofContainer(0x600,
                minis(0x601, List.of(1, 4), List.of(2, 1)),
                minis(0x602, List.of(2, 3), List.of(0, 0)),
                minis(0x602, List.of(2, 3), List.of(1, 1)),
                AlamoChunk.ofData(0x603, proxy())));
        return file.toBytes();
    }

    private static byte[] createAnimation(boolean shared) {
        AlamoMiniChunks info = new AlamoMiniChunks();
        info.put(1, AlamoMiniChunks.bytesOf(3));
        info.put(2, AlamoMiniChunks.bytesOf(30f));
        info.put(3, AlamoMiniChunks.bytesOf(2));
        if (shared) {
            for (int id = 0x0B; id <= 0x0D; id++) info.put(id, AlamoMiniChunks.bytesOf(0));
        }
        AlamoChunk root = AlamoChunk.ofContainer(0x1000, AlamoChunk.ofData(0x1001, info.toBytes()));
        for (int i = 0; i < 2; i++) {
            AlamoMiniChunks bone = new AlamoMiniChunks();
            bone.put(4, AlamoMiniChunks.bytesOf("Bone" + i));
            bone.put(5, AlamoMiniChunks.bytesOf(i));
            bone.put(6, AlamoMiniChunks.bytesOf(1f, 2f, 3f));
            bone.put(7, AlamoMiniChunks.bytesOf(0f, 0f, 0f));
            if (shared) {
                for (int id = 0x0E; id <= 0x10; id++) bone.put(id, new byte[]{-1, -1});
            }
            root.getChildren().add(AlamoChunk.ofContainer(0x1002, AlamoChunk.ofData(0x1003, bone.toBytes())));
        }
        AlamoChunkFile file = new AlamoChunkFile();
        file.getRoots().add(root);
        return file.toBytes();
    }

    private static AlamoChunk bone(int parent, float x, float y, float z) {
        ByteBuffer data = buffer(60);
        data.putInt(parent).putInt(1).putInt(0);
        for (float value : new float[]{1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z}) data.putFloat(value);
        return AlamoChunk.ofData(0x206, data.array());
    }

    private static AlamoChunk parameter(int id, String name, byte[] value) {
        AlamoMiniChunks minis = new AlamoMiniChunks();
        minis.put(1, AlamoMiniChunks.bytesOf(name));
        minis.put(2, value);
        return AlamoChunk.ofData(id, minis.toBytes());
    }

    private static AlamoChunk minis(int id, List<Integer> ids, List<Integer> values) {
        AlamoMiniChunks minis = new AlamoMiniChunks();
        for (int i = 0; i < ids.size(); i++) minis.put(ids.get(i), AlamoMiniChunks.bytesOf(values.get(i)));
        return AlamoChunk.ofData(id, minis.toBytes());
    }

    private static byte[] proxy() {
        AlamoMiniChunks minis = new AlamoMiniChunks();
        minis.put(5, AlamoMiniChunks.bytesOf("p_engine"));
        minis.put(6, AlamoMiniChunks.bytesOf(1));
        return minis.toBytes();
    }

    private static byte[] ints(int size, int... values) {
        ByteBuffer data = buffer(size);
        for (int value : values) data.putInt(value);
        return data.array();
    }

    private static ByteBuffer buffer(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }
}
