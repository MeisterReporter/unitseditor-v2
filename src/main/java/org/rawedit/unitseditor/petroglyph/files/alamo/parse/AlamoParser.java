package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import org.apache.commons.io.IOUtils;
import org.joml.Vector3f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.LightChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialParameter;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.ProxyChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.EmitterConnections;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.BoxPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CubePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CylinderPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterField;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.ExactPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroupSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.SpherePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.InterpolationType;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Track;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Reads Alamo models and particle systems (.alo).
 * <p>
 * The parsed objects keep the chunks they were read from, so {@link AlamoWriter} can write everything back that was not
 * changed. The format is described in the documentation of "EAW Advanced" (assets/alo).
 */
public class AlamoParser {

    private static final Logger log = Logger.getClientInstance();

    /*
     * Headers as returned by getHeader(): the first four bytes as signed decimal numbers, one after the other.
     */
    public static final String SKELETON = "0200";
    public static final String MESH = "0400";
    public static final String LIGHTS = "01900";
    public static final String OBJECTS_AND_PROXIES = "0600";
    public static final String PARTICLE = "0900";

    // Models
    static final int CHUNK_SKELETON = 0x200;
    static final int CHUNK_BONE_COUNT = 0x201;
    static final int CHUNK_BONE = 0x202;
    static final int CHUNK_BONE_NAME = 0x203;
    static final int CHUNK_BONE_DATA = 0x205;
    static final int CHUNK_BONE_DATA_BILLBOARD = 0x206;
    static final int CHUNK_MESH = 0x400;
    static final int CHUNK_MESH_NAME = 0x401;
    static final int CHUNK_MESH_INFO = 0x402;
    static final int CHUNK_MATERIAL = 0x10100;
    static final int CHUNK_SHADER = 0x10101;
    static final int CHUNK_GEOMETRY = 0x10000;
    static final int CHUNK_GEOMETRY_INFO = 0x10001;
    static final int CHUNK_VERTEX_FORMAT = 0x10002;
    static final int CHUNK_INDICES = 0x10004;
    static final int CHUNK_VERTICES_LEGACY = 0x10005;
    static final int CHUNK_BONE_MAPPING = 0x10006;
    static final int CHUNK_VERTICES = 0x10007;
    static final int CHUNK_LIGHT = 0x1300;
    static final int CHUNK_LIGHT_NAME = 0x1301;
    static final int CHUNK_LIGHT_DATA = 0x1302;
    static final int CHUNK_CONNECTIONS = 0x600;
    static final int CHUNK_CONNECTION_COUNTS = 0x601;
    static final int CHUNK_OBJECT_CONNECTION = 0x602;
    static final int CHUNK_PROXY = 0x603;

    static final int OFFSET_MESH_BOUNDS = 4;
    static final int OFFSET_MESH_HIDDEN = 32;
    static final int OFFSET_MESH_COLLISION = 36;

    static final int MINI_PARAMETER_NAME = 0x01;
    static final int MINI_PARAMETER_VALUE = 0x02;
    static final int MINI_CONNECTION_COUNT = 0x01;
    static final int MINI_CONNECTION_OBJECT = 0x02;
    static final int MINI_CONNECTION_BONE = 0x03;
    static final int MINI_PROXY_COUNT = 0x04;
    static final int MINI_PROXY_NAME = 0x05;
    static final int MINI_PROXY_BONE = 0x06;
    static final int MINI_PROXY_HIDDEN = 0x07;
    static final int MINI_PROXY_ALT = 0x08;

    // Particle systems
    static final int CHUNK_PARTICLE_SYSTEM = 0x900;
    static final int CHUNK_SYSTEM_NAME = 0x00;
    static final int CHUNK_SYSTEM_ID = 0x01;
    static final int CHUNK_SYSTEM_PERSIST = 0x02;
    static final int CHUNK_EMITTERS = 0x800;
    static final int CHUNK_EMITTER = 0x700;
    static final int CHUNK_EMITTER_PROPERTIES = 0x02;
    static final int CHUNK_COLOR_TEXTURE = 0x03;
    static final int CHUNK_EMITTER_NAME = 0x16;
    static final int CHUNK_PROPERTY_GROUPS = 0x29;
    static final int CHUNK_PROPERTY_GROUP = 0x1100;
    static final int CHUNK_PROPERTY_GROUP_DATA = 0x1101;
    static final int CHUNK_TRACKS = 0x01;
    static final int CHUNK_TRACK_PROPERTIES = 0x00;
    static final int CHUNK_TRACK_KEYS = 0x01;
    static final int CHUNK_EMITTER_CONNECTIONS = 0x36;
    static final int CHUNK_BUMP_DEPTH_TEXTURE = 0x45;

    static final int MINI_FIRST_KEY = 0x02;
    static final int MINI_LAST_KEY = 0x03;
    static final int MINI_INTERPOLATION = 0x04;
    static final int MINI_KEYFRAME = 0x05;
    static final int MINI_DEATH_EMITTER = 0x37;
    static final int MINI_BIRTH_EMITTER = 0x39;

    static final int TRACK_COUNT = 7;
    static final int COLOR_TRACK_COUNT = 4;

    /**
     * Offsets of a property group's fields.
     */
    static final int GROUP_TYPE = 0;
    static final int GROUP_MIN = 4;
    static final int GROUP_MAX = 16;
    static final int GROUP_SIDE_LENGTH = 28;
    static final int GROUP_SPHERE_RADIUS = 32;
    static final int GROUP_SPHERE_EDGE = 36;
    static final int GROUP_CYLINDER_RADIUS = 40;
    static final int GROUP_CYLINDER_EDGE = 44;
    static final int GROUP_CYLINDER_HEIGHT = 48;
    static final int GROUP_VALUE = 52;
    static final int GROUP_SIZE = 64;

    private BiConsumer<Long, Long> progressListener;

    public void setProgressListener(BiConsumer<Long, Long> listener) {
        this.progressListener = listener;
    }

    private void reportProgress(long current, long max) {
        if (progressListener != null) progressListener.accept(current, max);
    }

    public static String getHeader(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            return getHeader(in.readNBytes(4));
        }
    }

    public static String getHeader(byte[] bytes) throws IOException {
        if (bytes.length < 4) {
            throw new IOException("Could not read 4 bytes for header");
        }
        StringBuilder header = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            header.append(bytes[i]);
        }
        return header.toString();
    }

    /**
     * Whether the bytes are a particle system and not a model.
     */
    public static boolean isParticleFile(byte[] bytes) {
        return bytes.length >= AlamoChunk.HEADER_SIZE && (bytes[0] & 0xFF) == 0x00 && (bytes[1] & 0xFF) == 0x09
                && bytes[2] == 0 && bytes[3] == 0;
    }

    // -----------
    // 3D Model --
    // -----------

    /**
     * Reads a model and closes the stream.
     *
     * @return the model, or null if the stream does not hold one. The reason is logged.
     */
    public AlamoObjectFile parseModel(InputStream in) {
        try (in) {
            return parseModel(IOUtils.toByteArray(in));
        } catch (IOException e) {
            log.error(e);
            return null;
        }
    }

    /**
     * Reads a model.
     *
     * @throws IOException if the bytes are no model or the file is damaged
     */
    public AlamoObjectFile parseModel(byte[] bytes) throws IOException {
        if (isParticleFile(bytes)) throw new IOException("This is a particle system, not a model");
        reportProgress(0, bytes.length);

        AlamoChunkFile chunks = AlamoChunkFile.parse(bytes);
        AlamoObjectFile model = new AlamoObjectFile();
        model.setChunks(chunks);
        AlamoChunk connections = null;
        for (AlamoChunk chunk : chunks.getRoots()) {
            switch (chunk.getId()) {
                case CHUNK_SKELETON -> readSkeleton(chunk, model);
                case CHUNK_MESH -> model.addMesh(readMesh(chunk));
                case CHUNK_LIGHT -> model.addLight(readLight(chunk));
                case CHUNK_CONNECTIONS -> connections = chunk;
                default -> log.debug("Unknown chunk 0x%X in the model".formatted(chunk.getId()));
            }
        }
        if (model.getBones().isEmpty() && model.getObjects().isEmpty()) {
            throw new IOException("The file has neither bones nor meshes");
        }
        // Objects are only known once all meshes and lights are read
        if (connections != null) readConnections(connections, model);

        reportProgress(bytes.length, bytes.length);
        return model;
    }

    /* READ SKELETON */

    private void readSkeleton(AlamoChunk skeleton, AlamoObjectFile model) {
        for (AlamoChunk chunk : skeleton.getChildren(CHUNK_BONE)) {
            AlamoChunk name = chunk.getChild(CHUNK_BONE_NAME);
            Bone bone = new Bone(name != null ? name.getString() : "", model);
            bone.setChunk(chunk);
            AlamoChunk data = boneData(chunk);
            if (data != null) {
                bone.setParentIndex(data.getInt(0));
                bone.setVisible(data.getInt(4) != 0);
                if (data.getId() == CHUNK_BONE_DATA_BILLBOARD) bone.setBillboard(data.getInt(8));
                float[] matrix = new float[12];
                int offset = boneMatrixOffset(data);
                for (int i = 0; i < matrix.length; i++) {
                    matrix[i] = data.getFloat(offset + i * 4);
                }
                bone.setMatrix(matrix);
            }
            model.getBones().add(bone);
        }
    }

    static AlamoChunk boneData(AlamoChunk bone) {
        AlamoChunk data = bone.getChild(CHUNK_BONE_DATA_BILLBOARD);
        return data != null ? data : bone.getChild(CHUNK_BONE_DATA);
    }

    /**
     * Only the newer layout has a billboard mode in front of the matrix.
     */
    static int boneMatrixOffset(AlamoChunk boneData) {
        return boneData.getId() == CHUNK_BONE_DATA_BILLBOARD ? 12 : 8;
    }

    /* READ MESH */

    private MeshChunk readMesh(AlamoChunk chunk) throws IOException {
        MeshChunk mesh = new MeshChunk();
        mesh.setChunk(chunk);
        MaterialInfo material = null;
        for (AlamoChunk child : chunk.getChildren()) {
            switch (child.getId()) {
                case CHUNK_MESH_NAME -> mesh.setName(child.getString());
                case CHUNK_MESH_INFO -> {
                    mesh.setMaterialCount(child.getInt(0));
                    mesh.setBounds(readFloats(child, OFFSET_MESH_BOUNDS, 3),
                            readFloats(child, OFFSET_MESH_BOUNDS + 12, 3));
                    mesh.setVisible(child.getInt(OFFSET_MESH_HIDDEN) == 0);
                    mesh.setCollision(child.getInt(OFFSET_MESH_COLLISION) != 0);
                }
                case CHUNK_MATERIAL -> material = readMaterial(child);
                case CHUNK_GEOMETRY -> {
                    // A geometry uses the material in front of it
                    if (material == null) {
                        throw new IOException("Mesh '%s' has a geometry without a material".formatted(mesh.getName()));
                    }
                    SubMeshChunk subMesh = readGeometry(child, mesh.getName());
                    subMesh.setMaterialInfo(material);
                    subMesh.setName(mesh.getName());
                    mesh.addSubMesh(subMesh);
                }
                default -> log.debug("Unknown chunk 0x%X in a mesh".formatted(child.getId()));
            }
        }
        return mesh;
    }

    private static float[] readFloats(AlamoChunk chunk, int offset, int count) {
        float[] values = new float[count];
        for (int i = 0; i < count; i++) {
            values[i] = chunk.getFloat(offset + i * 4);
        }
        return values;
    }

    private MaterialInfo readMaterial(AlamoChunk chunk) {
        MaterialInfo material = new MaterialInfo();
        material.setChunk(chunk);
        for (AlamoChunk child : chunk.getChildren()) {
            if (child.getId() == CHUNK_SHADER) {
                material.setShaderName(child.getString());
                continue;
            }
            MaterialParameter.Type type = MaterialParameter.Type.fromChunkId(child.getId());
            if (type == null) continue;
            AlamoMiniChunks minis = AlamoMiniChunks.parse(child.getData());
            AlamoMiniChunks.Mini name = minis.get(MINI_PARAMETER_NAME);
            if (name == null) continue;
            Object value = readParameterValue(minis, type);
            material.addParameter(new MaterialParameter(child, name.getString(), type, value));
        }
        return material;
    }

    static Object readParameterValue(AlamoMiniChunks minis, MaterialParameter.Type type) {
        AlamoMiniChunks.Mini value = minis.get(MINI_PARAMETER_VALUE);
        if (value == null) return type.defaultValue();
        return switch (type) {
            case INT -> value.getInt(0);
            case FLOAT -> value.getFloat(0);
            case FLOAT3, FLOAT4 -> {
                float[] numbers = new float[type.getComponents()];
                for (int i = 0; i < numbers.length; i++) {
                    numbers[i] = value.getFloat(i * 4);
                }
                yield numbers;
            }
            case TEXTURE -> value.getString();
        };
    }

    private SubMeshChunk readGeometry(AlamoChunk chunk, String meshName) throws IOException {
        SubMeshChunk subMesh = new SubMeshChunk();
        AlamoChunk info = chunk.getChild(CHUNK_GEOMETRY_INFO);
        if (info == null) throw new IOException("Mesh '%s' has no vertex counts".formatted(meshName));
        int vertexCount = info.getInt(0);
        int triangleCount = info.getInt(4);

        for (AlamoChunk child : chunk.getChildren()) {
            switch (child.getId()) {
                case CHUNK_VERTEX_FORMAT -> subMesh.setVertexFormat(child.getString());
                case CHUNK_VERTICES, CHUNK_VERTICES_LEGACY -> {
                    int stride = child.getId() == CHUNK_VERTICES
                            ? SubMeshChunk.STRIDE_STANDARD : SubMeshChunk.STRIDE_LEGACY;
                    if (vertexCount < 0 || (long) vertexCount * stride > child.getData().length) {
                        throw new IOException("Mesh '%s' has fewer vertices than it says".formatted(meshName));
                    }
                    subMesh.setVertexData(child.getData(), stride, vertexCount);
                }
                case CHUNK_INDICES -> {
                    if (triangleCount < 0 || triangleCount * 6L > child.getData().length) {
                        throw new IOException("Mesh '%s' has fewer triangles than it says".formatted(meshName));
                    }
                    ByteBuffer buffer = child.buffer();
                    int[] indices = new int[triangleCount * 3];
                    for (int i = 0; i < indices.length; i++) {
                        indices[i] = buffer.getShort(i * 2) & 0xFFFF;
                        if (indices[i] >= vertexCount) {
                            throw new IOException("Mesh '%s' uses vertex %d of %d".formatted(meshName, indices[i],
                                    vertexCount));
                        }
                    }
                    subMesh.setIndices(indices);
                }
                case CHUNK_BONE_MAPPING -> {
                    int[] mapping = new int[child.getData().length / 4];
                    for (int i = 0; i < mapping.length; i++) {
                        mapping[i] = child.getInt(i * 4);
                    }
                    subMesh.setBoneMapping(mapping);
                }
                default -> {
                    // Collision trees and unknown chunks are only kept
                }
            }
        }
        return subMesh;
    }

    /* READ LIGHT */

    private LightChunk readLight(AlamoChunk chunk) {
        LightChunk light = new LightChunk();
        light.setChunk(chunk);
        AlamoChunk name = chunk.getChild(CHUNK_LIGHT_NAME);
        if (name != null) light.setName(name.getString());
        AlamoChunk data = chunk.getChild(CHUNK_LIGHT_DATA);
        if (data != null) {
            light.setType(data.getInt(0));
            light.setColor(readFloats(data, 4, 3));
            light.setIntensity(data.getFloat(16));
            light.setFarAttenuationEnd(data.getFloat(20));
            light.setFarAttenuationStart(data.getFloat(24));
            light.setHotspotSize(data.getFloat(28));
            light.setFalloffSize(data.getFloat(32));
        }
        return light;
    }

    /* READ CONNECTIONS */

    private void readConnections(AlamoChunk connections, AlamoObjectFile model) {
        for (AlamoChunk chunk : connections.getChildren()) {
            if (chunk.getId() == CHUNK_OBJECT_CONNECTION) {
                AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
                int object = intOf(minis, MINI_CONNECTION_OBJECT, -1);
                int bone = intOf(minis, MINI_CONNECTION_BONE, -1);
                if (object < 0 || object >= model.getObjects().size()) {
                    log.warning("The model connects object %d, which does not exist".formatted(object));
                    continue;
                }
                if (model.getObjects().get(object) instanceof MeshChunk mesh) {
                    mesh.setConstraintBoneIndex(bone);
                } else if (model.getObjects().get(object) instanceof LightChunk light) {
                    light.setConstraintBoneIndex(bone);
                }
            } else if (chunk.getId() == CHUNK_PROXY) {
                AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
                AlamoMiniChunks.Mini name = minis.get(MINI_PROXY_NAME);
                ProxyChunk proxy = new ProxyChunk(chunk, name != null ? name.getString() : "",
                        intOf(minis, MINI_PROXY_BONE, 0));
                proxy.setHidden(intOf(minis, MINI_PROXY_HIDDEN, 0) != 0);
                proxy.setAltDecreaseStayHidden(intOf(minis, MINI_PROXY_ALT, 0) != 0);
                model.getProxies().add(proxy);
            }
        }
    }

    static int intOf(AlamoMiniChunks minis, int id, int fallback) {
        AlamoMiniChunks.Mini mini = minis.get(id);
        return mini != null ? mini.getInt(0) : fallback;
    }

    // -----------
    // Particle --
    // -----------

    /**
     * Parses a particle file from an input stream and closes it.
     */
    public ParticleFile parseParticle(InputStream in) throws IOException {
        try (in) {
            return parseParticle(IOUtils.toByteArray(in));
        }
    }

    /**
     * Parses a particle file.
     *
     * @throws IOException if the bytes are no particle system
     */
    public ParticleFile parseParticle(byte[] bytes) throws IOException {
        if (!isParticleFile(bytes)) throw new IOException("This is not a particle system");
        reportProgress(0, bytes.length);

        AlamoChunkFile chunks = AlamoChunkFile.parse(bytes);
        AlamoChunk root = chunks.getRoot(CHUNK_PARTICLE_SYSTEM);
        if (root == null) throw new IOException("The particle system is cut off");

        ParticleFile file = new ParticleFile();
        file.setChunks(chunks);
        for (AlamoChunk chunk : root.getChildren()) {
            switch (chunk.getId()) {
                case CHUNK_SYSTEM_NAME -> file.setName(chunk.getString());
                case CHUNK_SYSTEM_ID -> file.setId(chunk.getInt(0));
                case CHUNK_SYSTEM_PERSIST -> file.setPersist(chunk.getData().length > 0 && chunk.getData()[0] != 0);
                case CHUNK_EMITTERS -> {
                    for (AlamoChunk emitter : chunk.getChildren(CHUNK_EMITTER)) {
                        file.addEmitter(readEmitter(emitter));
                    }
                }
                default -> log.debug("Unknown chunk 0x%X in the particle system".formatted(chunk.getId()));
            }
        }
        reportProgress(bytes.length, bytes.length);
        return file;
    }

    /**
     * Reads a single emitter.
     */
    public static ParticleEmitter readEmitter(AlamoChunk chunk) {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setChunk(chunk);
        for (AlamoChunk child : chunk.getChildren()) {
            switch (child.getId()) {
                case CHUNK_EMITTER_NAME -> emitter.setName(child.getString());
                case CHUNK_COLOR_TEXTURE -> emitter.setColorTexture(child.getString());
                case CHUNK_BUMP_DEPTH_TEXTURE -> emitter.setBumpDepthTexture(child.getString());
                case CHUNK_EMITTER_PROPERTIES -> emitter.setProperties(readProperties(child));
                case CHUNK_PROPERTY_GROUPS -> emitter.setPropertyGroups(readPropertyGroups(child));
                case CHUNK_TRACKS -> emitter.setTracks(readTracks(child));
                case CHUNK_EMITTER_CONNECTIONS -> emitter.setConnections(readEmitterConnections(child));
                default -> log.debug("Unknown chunk 0x%X in an emitter".formatted(child.getId()));
            }
        }
        return emitter;
    }

    static EmitterProperties readProperties(AlamoChunk chunk) {
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        EmitterProperties properties = new EmitterProperties();
        for (EmitterField<?> field : EmitterField.ALL) {
            field.read(minis, properties);
        }
        return properties;
    }

    /**
     * Reads the property groups: initial speed, lifetime and position.
     */
    static PropertyGroupSet readPropertyGroups(AlamoChunk chunk) {
        PropertyGroupSet groups = new PropertyGroupSet();
        List<AlamoChunk> data = propertyGroupData(chunk);
        if (!data.isEmpty()) groups.setInitialSpeed(readPropertyGroup(data.get(0)));
        if (data.size() > 1) groups.setLifetime(readPropertyGroup(data.get(1)));
        if (data.size() > 2) groups.setPosition(readPropertyGroup(data.get(2)));
        return groups;
    }

    static List<AlamoChunk> propertyGroupData(AlamoChunk groups) {
        List<AlamoChunk> result = new ArrayList<>();
        for (AlamoChunk group : groups.getChildren(CHUNK_PROPERTY_GROUP)) {
            AlamoChunk data = group.getChild(CHUNK_PROPERTY_GROUP_DATA);
            if (data != null) result.add(data);
        }
        return result;
    }

    static PropertyGroup readPropertyGroup(AlamoChunk data) {
        return switch (data.getInt(GROUP_TYPE)) {
            case 1 -> new BoxPropertyGroup(readVector(data, GROUP_MIN), readVector(data, GROUP_MAX));
            case 2 -> new CubePropertyGroup(data.getFloat(GROUP_SIDE_LENGTH));
            case 3 -> new SpherePropertyGroup(data.getFloat(GROUP_SPHERE_RADIUS),
                    data.getInt(GROUP_SPHERE_EDGE) != 0);
            case 4 -> new CylinderPropertyGroup(data.getFloat(GROUP_CYLINDER_RADIUS),
                    data.getFloat(GROUP_CYLINDER_HEIGHT), data.getInt(GROUP_CYLINDER_EDGE) != 0);
            default -> new ExactPropertyGroup(readVector(data, GROUP_VALUE));
        };
    }

    private static Vector3f readVector(AlamoChunk chunk, int offset) {
        return new Vector3f(chunk.getFloat(offset), chunk.getFloat(offset + 4), chunk.getFloat(offset + 8));
    }

    /**
     * Reads the 7 tracks. Each one is a chunk with its properties, followed by a chunk with its keys.
     */
    static TrackSet readTracks(AlamoChunk chunk) {
        TrackSet tracks = new TrackSet();
        int index = -1;
        for (AlamoChunk child : chunk.getChildren()) {
            if (child.getId() == CHUNK_TRACK_PROPERTIES) index++;
            if (index < 0 || index >= TRACK_COUNT) continue;
            AlamoMiniChunks minis = AlamoMiniChunks.parse(child.getData());
            if (child.getId() == CHUNK_TRACK_PROPERTIES) {
                readTrackProperties(tracks.all().get(index), minis, index < COLOR_TRACK_COUNT);
            } else if (child.getId() == CHUNK_TRACK_KEYS) {
                readTrackKeys(tracks.all().get(index), minis, index < COLOR_TRACK_COUNT);
            }
        }
        return tracks;
    }

    @SuppressWarnings("unchecked")
    static void readTrackProperties(Track<?> track, AlamoMiniChunks minis, boolean isColor) {
        Track<Number> target = (Track<Number>) track;
        AlamoMiniChunks.Mini first = minis.get(MINI_FIRST_KEY);
        AlamoMiniChunks.Mini last = minis.get(MINI_LAST_KEY);
        AlamoMiniChunks.Mini interpolation = minis.get(MINI_INTERPOLATION);
        if (first != null) target.setFirstKey(isColor ? (Number) first.getByte() : (Number) first.getFloat(0));
        if (last != null) target.setLastKey(isColor ? (Number) last.getByte() : (Number) last.getFloat(0));
        if (interpolation != null) target.setInterpolation(InterpolationType.fromId(
                Math.clamp(interpolation.getInt(0), 0, 2)));
    }

    @SuppressWarnings("unchecked")
    static void readTrackKeys(Track<?> track, AlamoMiniChunks minis, boolean isColor) {
        Track<Number> target = (Track<Number>) track;
        for (AlamoMiniChunks.Mini mini : minis.getMinis()) {
            if (mini.getId() == MINI_KEYFRAME) target.addKeyframe(readKeyframe(mini, isColor));
        }
        target.sortKeyframes();
    }

    /**
     * A keyframe is its value, followed by its time. The value of a color track is an integer.
     */
    static Keyframe<Number> readKeyframe(AlamoMiniChunks.Mini mini, boolean isColor) {
        Number value = isColor ? (Number) (mini.getInt(0) & 0xFF) : (Number) mini.getFloat(0);
        return new Keyframe<>(mini.getFloat(4), value);
    }

    static EmitterConnections readEmitterConnections(AlamoChunk chunk) {
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        EmitterConnections connections = new EmitterConnections();
        connections.setDeathEmitterIndex(intOf(minis, MINI_DEATH_EMITTER, -1));
        connections.setBirthEmitterIndex(intOf(minis, MINI_BIRTH_EMITTER, -1));
        return connections;
    }
}
