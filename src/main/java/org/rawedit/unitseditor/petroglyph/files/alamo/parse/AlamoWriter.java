package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import org.joml.Vector3f;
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
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.ColorTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.FloatTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Track;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser.*;

/**
 * Writes Alamo models and particle systems (.alo).
 * <p>
 * The writer starts with a copy of the chunks the object was read from and changes only what differs from the object. An
 * object that was not edited gives the bytes of its file, and so does one whose edits were all undone. The chunks the
 * object refers to are never modified, so the same object can be written many times.
 */
public final class AlamoWriter {

    /**
     * The order in which the original files hold the properties of an emitter.
     */
    private static final int[] PROPERTY_ORDER = {
            4, 5, 7, 67, 8, 9, 10, 12, 15, 18, 19, 16, 20, 21, 23, 11, 35, 36, 37, 38, 39, 40, 42, 43, 44, 45, 46, 47,
            48, 49, 50, 51, 52, 53, 59, 60, 61, 62, 63, 64, 65, 66, 68, 70, 71, 72
    };

    private AlamoWriter() {
    }

    // --------
    // Model --
    // --------

    public static byte[] writeModel(AlamoObjectFile model) {
        if (model.getChunks() == null) {
            throw new IllegalArgumentException("Only models that were read from a file can be written");
        }
        Map<AlamoChunk, AlamoChunk> copies = new IdentityHashMap<>();
        AlamoChunkFile file = model.getChunks().copy(copies);

        writeSkeleton(model, file, copies);
        for (MeshChunk mesh : model.getMeshChunks()) {
            writeMesh(mesh, copies.get(mesh.getChunk()), copies);
        }
        for (LightChunk light : model.getLights()) {
            writeLight(light, copies.get(light.getChunk()));
        }
        writeConnections(model, file, copies);
        return file.toBytes();
    }

    /* WRITE SKELETON */

    private static void writeSkeleton(AlamoObjectFile model, AlamoChunkFile file,
                                      Map<AlamoChunk, AlamoChunk> copies) {
        AlamoChunk skeleton = file.getRoot(CHUNK_SKELETON);
        if (skeleton == null) return;

        boolean added = false;
        for (Bone bone : model.getBones()) {
            AlamoChunk chunk = copies.get(bone.getChunk());
            if (chunk == null) {
                chunk = AlamoChunk.ofContainer(CHUNK_BONE,
                        AlamoChunk.ofString(CHUNK_BONE_NAME, bone.getName()),
                        AlamoChunk.ofData(CHUNK_BONE_DATA_BILLBOARD, new byte[60]));
                skeleton.getChildren().add(chunk);
                added = true;
            }
            writeBone(bone, chunk);
        }
        if (added) {
            AlamoChunk count = skeleton.getChild(CHUNK_BONE_COUNT);
            if (count != null) count.setInt(0, model.getBones().size());
        }
    }

    private static void writeBone(Bone bone, AlamoChunk chunk) {
        writeString(chunk, CHUNK_BONE_NAME, bone.getName());
        AlamoChunk data = boneData(chunk);
        if (data == null) return;
        if (data.getId() == CHUNK_BONE_DATA && bone.getBillboard() != 0) {
            // The older layout has no billboard mode, so the bone gets the newer one
            AlamoChunk newer = AlamoChunk.ofData(CHUNK_BONE_DATA_BILLBOARD, new byte[60]);
            chunk.getChildren().set(chunk.getChildren().indexOf(data), newer);
            data = newer;
        }
        writeInt(data, 0, bone.getParentIndex());
        writeFlag(data, 4, bone.isVisible());
        if (data.getId() == CHUNK_BONE_DATA_BILLBOARD) writeInt(data, 8, bone.getBillboard());
        writeFloats(data, boneMatrixOffset(data), bone.getMatrix());
    }

    /* WRITE MESH */

    private static void writeMesh(MeshChunk mesh, AlamoChunk chunk, Map<AlamoChunk, AlamoChunk> copies) {
        writeString(chunk, CHUNK_MESH_NAME, mesh.getName());
        AlamoChunk info = chunk.getChild(CHUNK_MESH_INFO);
        if (info != null) {
            writeFlag(info, OFFSET_MESH_HIDDEN, !mesh.isVisible());
            writeFlag(info, OFFSET_MESH_COLLISION, mesh.hasCollision());
        }
        for (SubMeshChunk subMesh : mesh.getMeshes()) {
            MaterialInfo material = subMesh.getMaterialInfo();
            writeMaterial(material, copies.get(material.getChunk()), copies);
        }
    }

    private static void writeMaterial(MaterialInfo material, AlamoChunk chunk,
                                      Map<AlamoChunk, AlamoChunk> copies) {
        writeString(chunk, CHUNK_SHADER, material.getShaderName());

        // Drop the removed parameters. Those that could not be read are not ours to remove.
        Set<AlamoChunk> kept = Collections.newSetFromMap(new IdentityHashMap<>());
        for (MaterialParameter parameter : material.getParameters()) {
            if (parameter.getChunk() != null) kept.add(copies.get(parameter.getChunk()));
        }
        chunk.getChildren().removeIf(child -> MaterialParameter.Type.fromChunkId(child.getId()) != null
                && !kept.contains(child)
                && AlamoMiniChunks.parse(child.getData()).get(MINI_PARAMETER_NAME) != null);

        int position = chunk.getChildren().indexOf(chunk.getChild(CHUNK_SHADER)) + 1;
        for (MaterialParameter parameter : material.getParameters()) {
            AlamoChunk child = copies.get(parameter.getChunk());
            if (child == null) {
                AlamoMiniChunks minis = new AlamoMiniChunks();
                minis.put(MINI_PARAMETER_NAME, AlamoMiniChunks.bytesOf(parameter.getName()));
                minis.put(MINI_PARAMETER_VALUE, parameterBytes(parameter));
                child = AlamoChunk.ofData(parameter.getType().getChunkId(), minis.toBytes());
                chunk.getChildren().add(position, child);
            } else {
                AlamoMiniChunks minis = AlamoMiniChunks.parse(child.getData());
                Object stored = readParameterValue(minis, parameter.getType());
                if (!MaterialParameter.sameValue(stored, parameter.getValue())) {
                    minis.put(MINI_PARAMETER_VALUE, parameterBytes(parameter));
                    child.setData(minis.toBytes());
                }
            }
            position = chunk.getChildren().indexOf(child) + 1;
        }
    }

    private static byte[] parameterBytes(MaterialParameter parameter) {
        return switch (parameter.getType()) {
            case INT -> AlamoMiniChunks.bytesOf((int) parameter.getValue());
            case FLOAT -> AlamoMiniChunks.bytesOf((float) parameter.getValue());
            case FLOAT3, FLOAT4 -> AlamoMiniChunks.bytesOf((float[]) parameter.getValue());
            case TEXTURE -> AlamoMiniChunks.bytesOf((String) parameter.getValue());
        };
    }

    /* WRITE LIGHT */

    private static void writeLight(LightChunk light, AlamoChunk chunk) {
        writeString(chunk, CHUNK_LIGHT_NAME, light.getName());
        AlamoChunk data = chunk.getChild(CHUNK_LIGHT_DATA);
        if (data == null) return;
        writeInt(data, 0, light.getType());
        writeFloats(data, 4, light.getColor());
        writeFloats(data, 16, light.getIntensity(), light.getFarAttenuationEnd(), light.getFarAttenuationStart(),
                light.getHotspotSize(), light.getFalloffSize());
    }

    /* WRITE CONNECTIONS */

    private static void writeConnections(AlamoObjectFile model, AlamoChunkFile file,
                                         Map<AlamoChunk, AlamoChunk> copies) {
        AlamoChunk connections = file.getRoot(CHUNK_CONNECTIONS);
        boolean isNew = connections == null;
        if (isNew) {
            AlamoMiniChunks counts = new AlamoMiniChunks();
            counts.put(MINI_CONNECTION_COUNT, AlamoMiniChunks.bytesOf(0));
            counts.put(MINI_PROXY_COUNT, AlamoMiniChunks.bytesOf(0));
            connections = AlamoChunk.ofContainer(CHUNK_CONNECTIONS,
                    AlamoChunk.ofData(CHUNK_CONNECTION_COUNTS, counts.toBytes()));
        }
        List<AlamoChunk> children = connections.getChildren();
        int objectCount = connections.getChildren(CHUNK_OBJECT_CONNECTION).size();
        int proxyCount = connections.getChildren(CHUNK_PROXY).size();

        // Objects
        for (int i = 0; i < model.getObjects().size(); i++) {
            Object object = model.getObjects().get(i);
            int bone = object instanceof MeshChunk mesh
                    ? mesh.getConstraintBoneIndex() : ((LightChunk) object).getConstraintBoneIndex();
            boolean found = false;
            for (AlamoChunk chunk : connections.getChildren(CHUNK_OBJECT_CONNECTION)) {
                AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
                if (intOf(minis, MINI_CONNECTION_OBJECT, -1) != i) continue;
                found = true;
                if (bone < 0) {
                    children.remove(chunk);
                } else {
                    writeMiniInt(chunk, minis, MINI_CONNECTION_BONE, bone, -1);
                }
            }
            if (!found && bone >= 0) {
                AlamoMiniChunks minis = new AlamoMiniChunks();
                minis.put(MINI_CONNECTION_OBJECT, AlamoMiniChunks.bytesOf(i));
                minis.put(MINI_CONNECTION_BONE, AlamoMiniChunks.bytesOf(bone));
                children.add(indexBehind(children, CHUNK_OBJECT_CONNECTION, CHUNK_CONNECTION_COUNTS),
                        AlamoChunk.ofData(CHUNK_OBJECT_CONNECTION, minis.toBytes()));
            }
        }

        // Proxies
        Set<AlamoChunk> kept = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ProxyChunk proxy : model.getProxies()) {
            AlamoChunk chunk = copies.get(proxy.getChunk());
            if (chunk == null) {
                chunk = AlamoChunk.ofData(CHUNK_PROXY, new byte[0]);
                children.add(indexBehind(children, CHUNK_PROXY, CHUNK_OBJECT_CONNECTION, CHUNK_CONNECTION_COUNTS),
                        chunk);
            }
            kept.add(chunk);
            writeProxy(proxy, chunk);
        }
        children.removeIf(child -> child.getId() == CHUNK_PROXY && !kept.contains(child));

        if (isNew) {
            // Only the counts, so there was nothing to connect
            if (children.size() == 1) return;
            file.getRoots().add(connections);
        }
        AlamoChunk countChunk = connections.getChild(CHUNK_CONNECTION_COUNTS);
        if (countChunk == null) return;
        AlamoMiniChunks counts = AlamoMiniChunks.parse(countChunk.getData());
        addToMiniInt(countChunk, counts, MINI_CONNECTION_COUNT,
                connections.getChildren(CHUNK_OBJECT_CONNECTION).size() - objectCount);
        addToMiniInt(countChunk, counts, MINI_PROXY_COUNT, connections.getChildren(CHUNK_PROXY).size() - proxyCount);
    }

    private static void addToMiniInt(AlamoChunk chunk, AlamoMiniChunks minis, int id, int difference) {
        writeMiniInt(chunk, minis, id, intOf(minis, id, 0) + difference, 0);
    }

    private static void writeProxy(ProxyChunk proxy, AlamoChunk chunk) {
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        AlamoMiniChunks.Mini name = minis.get(MINI_PROXY_NAME);
        if (name == null || !name.getString().equals(proxy.getName())) {
            minis.put(MINI_PROXY_NAME, AlamoMiniChunks.bytesOf(proxy.getName()));
            chunk.setData(minis.toBytes());
        }
        if (minis.get(MINI_PROXY_BONE) == null) {
            minis.put(MINI_PROXY_BONE, AlamoMiniChunks.bytesOf(proxy.getBoneIndex()));
            chunk.setData(minis.toBytes());
        }
        writeMiniInt(chunk, minis, MINI_PROXY_BONE, proxy.getBoneIndex(), 0);
        if (proxy.isHidden() != (intOf(minis, MINI_PROXY_HIDDEN, 0) != 0)) {
            writeMiniInt(chunk, minis, MINI_PROXY_HIDDEN, proxy.isHidden() ? 1 : 0, 0);
        }
        if (proxy.isAltDecreaseStayHidden() != (intOf(minis, MINI_PROXY_ALT, 0) != 0)) {
            writeMiniInt(chunk, minis, MINI_PROXY_ALT, proxy.isAltDecreaseStayHidden() ? 1 : 0, 0);
        }
    }

    /**
     * The index behind the last chunk with the first of the ids that occurs, 0 if none does.
     */
    private static int indexBehind(List<AlamoChunk> chunks, int... ids) {
        for (int id : ids) {
            for (int i = chunks.size() - 1; i >= 0; i--) {
                if (chunks.get(i).getId() == id) return i + 1;
            }
        }
        return 0;
    }

    // ------------------
    // Particle system --
    // ------------------

    public static byte[] writeParticle(ParticleFile particle) {
        Map<AlamoChunk, AlamoChunk> copies = new IdentityHashMap<>();
        AlamoChunkFile file;
        if (particle.getChunks() != null) {
            file = particle.getChunks().copy(copies);
        } else {
            file = new AlamoChunkFile();
            file.getRoots().add(AlamoChunk.ofContainer(CHUNK_PARTICLE_SYSTEM,
                    AlamoChunk.ofString(CHUNK_SYSTEM_NAME, ""),
                    AlamoChunk.ofData(CHUNK_SYSTEM_ID, new byte[4]),
                    AlamoChunk.ofContainer(CHUNK_EMITTERS),
                    AlamoChunk.ofData(CHUNK_SYSTEM_PERSIST, new byte[1])));
        }

        AlamoChunk root = file.getRoot(CHUNK_PARTICLE_SYSTEM);
        writeString(root, CHUNK_SYSTEM_NAME, particle.getName());
        AlamoChunk id = root.getChild(CHUNK_SYSTEM_ID);
        if (id == null && particle.getId() != 0) {
            id = AlamoChunk.ofData(CHUNK_SYSTEM_ID, new byte[4]);
            root.getChildren().add(id);
        }
        if (id != null) writeInt(id, 0, particle.getId());
        AlamoChunk persist = root.getChild(CHUNK_SYSTEM_PERSIST);
        boolean persists = persist != null && persist.getData().length > 0 && persist.getData()[0] != 0;
        if (persists != particle.isPersist()) {
            if (persist == null) {
                persist = AlamoChunk.ofData(CHUNK_SYSTEM_PERSIST, new byte[1]);
                root.getChildren().add(persist);
            }
            persist.setData(AlamoMiniChunks.bytesOf(particle.isPersist()));
        }
        writeEmitters(particle, root);
        return file.toBytes();
    }

    private static void writeEmitters(ParticleFile particle, AlamoChunk root) {
        AlamoChunk emitters = root.getChild(CHUNK_EMITTERS);
        if (emitters == null || !emitters.isContainer()) {
            // An empty system may have an empty data chunk here
            if (particle.getEmitterCount() == 0) return;
            AlamoChunk container = AlamoChunk.ofContainer(CHUNK_EMITTERS);
            if (emitters == null) {
                root.getChildren().add(container);
            } else {
                root.getChildren().set(root.getChildren().indexOf(emitters), container);
            }
            emitters = container;
        }
        List<AlamoChunk> children = emitters.getChildren();
        List<AlamoChunk> others = children.stream().filter(child -> child.getId() != CHUNK_EMITTER).toList();
        children.clear();
        for (ParticleEmitter emitter : particle.getEmitters()) {
            children.add(writeEmitter(emitter));
        }
        children.addAll(others);
    }

    /**
     * Writes a single emitter into a new chunk.
     */
    public static AlamoChunk writeEmitter(ParticleEmitter emitter) {
        AlamoChunk chunk = emitter.getChunk() != null ? emitter.getChunk().copy() : emptyEmitter();
        writeProperties(emitter.getProperties(), childOf(chunk, CHUNK_EMITTER_PROPERTIES, false));
        writeString(chunk, CHUNK_COLOR_TEXTURE, emitter.getColorTexture(), new ParticleEmitter().getColorTexture());
        writeString(chunk, CHUNK_EMITTER_NAME, emitter.getName());
        writePropertyGroups(emitter.getPropertyGroups(), childOf(chunk, CHUNK_PROPERTY_GROUPS, true));
        writeTracks(emitter.getTracks(), childOf(chunk, CHUNK_TRACKS, true));
        writeEmitterConnections(emitter.getConnections(), chunk);
        writeString(chunk, CHUNK_BUMP_DEPTH_TEXTURE, emitter.getBumpDepthTexture(),
                new ParticleEmitter().getBumpDepthTexture());
        return chunk;
    }

    /**
     * Makes the chunks of an emitter with default values, in the order of the original files.
     */
    private static AlamoChunk emptyEmitter() {
        ParticleEmitter defaults = new ParticleEmitter();
        AlamoMiniChunks connections = new AlamoMiniChunks();
        connections.put(MINI_DEATH_EMITTER, AlamoMiniChunks.bytesOf(-1));
        connections.put(MINI_BIRTH_EMITTER, AlamoMiniChunks.bytesOf(-1));

        AlamoMiniChunks properties = new AlamoMiniChunks();
        for (int id : PROPERTY_ORDER) {
            byte[] data = switch (id) {
                // Nobody knows what these two are for, the original files always have these values
                case 21 -> AlamoMiniChunks.bytesOf(true);
                case 63 -> AlamoMiniChunks.bytesOf(50.0f);
                default -> encodeDefault(id);
            };
            properties.getMinis().add(new AlamoMiniChunks.Mini(id, data));
        }

        AlamoChunk groups = AlamoChunk.ofContainer(CHUNK_PROPERTY_GROUPS);
        for (int i = 0; i < 3; i++) {
            groups.getChildren().add(emptyPropertyGroup());
        }
        return AlamoChunk.ofContainer(CHUNK_EMITTER,
                AlamoChunk.ofData(CHUNK_EMITTER_PROPERTIES, properties.toBytes()),
                AlamoChunk.ofString(CHUNK_COLOR_TEXTURE, defaults.getColorTexture()),
                AlamoChunk.ofString(CHUNK_EMITTER_NAME, ""),
                groups,
                AlamoChunk.ofContainer(CHUNK_TRACKS),
                AlamoChunk.ofData(CHUNK_EMITTER_CONNECTIONS, connections.toBytes()),
                AlamoChunk.ofString(CHUNK_BUMP_DEPTH_TEXTURE, defaults.getBumpDepthTexture()));
    }

    private static byte[] encodeDefault(int id) {
        EmitterProperties defaults = new EmitterProperties();
        for (EmitterField<?> field : EmitterField.ALL) {
            if (field.id() == id) return field.encode(defaults);
        }
        throw new IllegalStateException("No emitter property " + id);
    }

    private static AlamoChunk emptyPropertyGroup() {
        return AlamoChunk.ofContainer(CHUNK_PROPERTY_GROUP,
                AlamoChunk.ofData(CHUNK_PROPERTY_GROUP_DATA, new byte[GROUP_SIZE]));
    }

    private static void writeProperties(EmitterProperties properties, AlamoChunk chunk) {
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        for (EmitterField<?> field : EmitterField.ALL) {
            field.write(properties, minis);
        }
        chunk.setData(minis.toBytes());
    }

    private static void writePropertyGroups(PropertyGroupSet groups, AlamoChunk chunk) {
        List<PropertyGroup> values = List.of(groups.getInitialSpeed(), groups.getLifetime(), groups.getPosition());
        while (propertyGroupData(chunk).size() < values.size()) {
            chunk.getChildren().add(emptyPropertyGroup());
        }
        List<AlamoChunk> data = propertyGroupData(chunk);
        for (int i = 0; i < values.size(); i++) {
            writePropertyGroup(values.get(i), data.get(i));
        }
    }

    /**
     * Writes the values that belong to the type of the group. The others stay, as every group has room for all types.
     */
    private static void writePropertyGroup(PropertyGroup group, AlamoChunk data) {
        if (readPropertyGroup(data).getType() != group.getType()) {
            data.setInt(GROUP_TYPE, group.getType().getId());
        }
        switch (group) {
            case BoxPropertyGroup box -> {
                writeVector(data, GROUP_MIN, box.getMin());
                writeVector(data, GROUP_MAX, box.getMax());
            }
            case CubePropertyGroup cube -> writeFloats(data, GROUP_SIDE_LENGTH, cube.getSideLength());
            case SpherePropertyGroup sphere -> {
                writeFloats(data, GROUP_SPHERE_RADIUS, sphere.getRadius());
                writeFlag(data, GROUP_SPHERE_EDGE, sphere.isOnEdgeOnly());
            }
            case CylinderPropertyGroup cylinder -> {
                writeFloats(data, GROUP_CYLINDER_RADIUS, cylinder.getRadius());
                writeFlag(data, GROUP_CYLINDER_EDGE, cylinder.isOnEdgeOnly());
                writeFloats(data, GROUP_CYLINDER_HEIGHT, cylinder.getHeight());
            }
            case ExactPropertyGroup exact -> writeVector(data, GROUP_VALUE, exact.getValue());
            default -> throw new IllegalArgumentException("Unknown property group " + group);
        }
    }

    private static void writeVector(AlamoChunk chunk, int offset, Vector3f vector) {
        writeFloats(chunk, offset, vector.x(), vector.y(), vector.z());
    }

    private static void writeTracks(TrackSet tracks, AlamoChunk chunk) {
        List<AlamoChunk> properties = chunk.getChildren(CHUNK_TRACK_PROPERTIES);
        List<AlamoChunk> keys = chunk.getChildren(CHUNK_TRACK_KEYS);
        for (int i = 0; i < TRACK_COUNT; i++) {
            boolean isColor = i < COLOR_TRACK_COUNT;
            Track<?> track = tracks.all().get(i);
            AlamoChunk trackProperties;
            AlamoChunk trackKeys;
            if (i < properties.size() && i < keys.size()) {
                trackProperties = properties.get(i);
                trackKeys = keys.get(i);
            } else {
                trackProperties = AlamoChunk.ofData(CHUNK_TRACK_PROPERTIES, new byte[0]);
                trackKeys = AlamoChunk.ofData(CHUNK_TRACK_KEYS, new byte[0]);
                chunk.getChildren().add(trackProperties);
                chunk.getChildren().add(trackKeys);
            }
            writeTrackProperties(track, trackProperties, isColor);
            writeTrackKeys(track, trackKeys, isColor);
        }
    }

    private static void writeTrackProperties(Track<?> track, AlamoChunk chunk, boolean isColor) {
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        boolean isNew = minis.getMinis().isEmpty();
        Track<?> stored = isColor ? new ColorTrack() : new FloatTrack();
        readTrackProperties(stored, minis, isColor);
        if (isNew || !track.getFirstKey().equals(stored.getFirstKey())) {
            minis.put(MINI_FIRST_KEY, keyBytes(track.getFirstKey(), isColor));
        }
        if (isNew || !track.getLastKey().equals(stored.getLastKey())) {
            minis.put(MINI_LAST_KEY, keyBytes(track.getLastKey(), isColor));
        }
        if (isNew || track.getInterpolation() != stored.getInterpolation()) {
            minis.put(MINI_INTERPOLATION, AlamoMiniChunks.bytesOf(track.getInterpolation().getId()));
        }
        chunk.setData(minis.toBytes());
    }

    private static byte[] keyBytes(Number value, boolean isColor) {
        return isColor ? new byte[]{(byte) value.intValue()} : AlamoMiniChunks.bytesOf(value.floatValue());
    }

    private static void writeTrackKeys(Track<?> track, AlamoChunk chunk, boolean isColor) {
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        Track<?> stored = isColor ? new ColorTrack() : new FloatTrack();
        readTrackKeys(stored, minis, isColor);
        if (sameKeys(track.getKeyframes(), stored.getKeyframes())) return;

        minis.getMinis().removeIf(mini -> mini.getId() == MINI_KEYFRAME);
        for (Keyframe<?> keyframe : track.getKeyframes().stream()
                .sorted((a, b) -> Float.compare(a.getTime(), b.getTime())).toList()) {
            int value = isColor ? keyframe.getValue().intValue()
                    : Float.floatToRawIntBits(keyframe.getValue().floatValue());
            minis.getMinis().add(new AlamoMiniChunks.Mini(MINI_KEYFRAME,
                    AlamoMiniChunks.bytesOf(Float.intBitsToFloat(value), keyframe.getTime())));
        }
        chunk.setData(minis.toBytes());
    }

    private static boolean sameKeys(List<? extends Keyframe<?>> a, List<? extends Keyframe<?>> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (Float.compare(a.get(i).getTime(), b.get(i).getTime()) != 0
                    || !a.get(i).getValue().equals(b.get(i).getValue())) return false;
        }
        return true;
    }

    private static void writeEmitterConnections(EmitterConnections connections, AlamoChunk emitter) {
        AlamoChunk chunk = emitter.getChild(CHUNK_EMITTER_CONNECTIONS);
        if (chunk == null) {
            if (!connections.hasDeathEmitter() && !connections.hasBirthEmitter()) return;
            chunk = childOf(emitter, CHUNK_EMITTER_CONNECTIONS, false);
        }
        AlamoMiniChunks minis = AlamoMiniChunks.parse(chunk.getData());
        writeMiniInt(chunk, minis, MINI_DEATH_EMITTER, connections.getDeathEmitterIndex(), -1);
        writeMiniInt(chunk, minis, MINI_BIRTH_EMITTER, connections.getBirthEmitterIndex(), -1);
    }

    // ----------
    // Helpers --
    // ----------

    /**
     * Finds a child or adds an empty one.
     */
    private static AlamoChunk childOf(AlamoChunk parent, int id, boolean container) {
        AlamoChunk child = parent.getChild(id);
        if (child == null) {
            child = container ? AlamoChunk.ofContainer(id) : AlamoChunk.ofData(id, new byte[0]);
            parent.getChildren().add(child);
        }
        return child;
    }

    private static void writeString(AlamoChunk parent, int id, String text) {
        writeString(parent, id, text, "");
    }

    /**
     * @param fallback the text that applies if the chunk is missing
     */
    private static void writeString(AlamoChunk parent, int id, String text, String fallback) {
        AlamoChunk child = parent.getChild(id);
        if (child != null) {
            child.setString(text);
        } else if (!fallback.equals(text)) {
            parent.getChildren().add(AlamoChunk.ofString(id, text));
        }
    }

    private static void writeInt(AlamoChunk chunk, int offset, int value) {
        if (chunk.getInt(offset) != value) chunk.setInt(offset, value);
    }

    /**
     * Any number but 0 means yes, so only a changed answer is written.
     */
    private static void writeFlag(AlamoChunk chunk, int offset, boolean value) {
        if ((chunk.getInt(offset) != 0) != value) chunk.setInt(offset, value ? 1 : 0);
    }

    private static void writeFloats(AlamoChunk chunk, int offset, float... values) {
        for (int i = 0; i < values.length; i++) {
            writeInt(chunk, offset + i * 4, Float.floatToRawIntBits(values[i]));
        }
    }

    private static void writeMiniInt(AlamoChunk chunk, AlamoMiniChunks minis, int id, int value, int fallback) {
        if (intOf(minis, id, fallback) == value) return;
        minis.put(id, AlamoMiniChunks.bytesOf(value));
        chunk.setData(minis.toBytes());
    }
}
