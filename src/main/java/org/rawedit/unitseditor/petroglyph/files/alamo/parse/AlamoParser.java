package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import org.apache.commons.io.IOUtils;
import org.apache.commons.math3.complex.Quaternion;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.vertice.Vertice;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.EmitterConnections;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleEmitter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.ParticleFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.BoxPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CubePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.CylinderPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.ExactPropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroupSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.SpherePropertyGroup;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.ColorTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.FloatTrack;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.InterpolationType;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Keyframe;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.Track;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;
import org.rawedit.unitseditor.util.CustomMath;

import java.awt.Component;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.BiConsumer;

@SuppressWarnings({"unused"})
public class AlamoParser {

    private static final Logger log = Logger.getClientInstance();

    public static final String SKELETON = "0200";
    public static final String MESH = "0400";
    public static final String LIGHTS = "01900";
    public static final String OBJECTS_AND_PROXIES = "0600";
    public static final String OBJECT_CONNECTION = "2600";
    public static final String READ_PROXY = "3600";

    public static final String SUB_MESH_INFORMATION = "1010";
    public static final String VERTEX_FORMAT = "2010";
    public static final String INDEX_BUFFER = "4010";
    public static final String VERTEX_BUFFER_1 = "5010";
    public static final String ANIMATION_MAPPING = "6010";
    public static final String VERTEX_BUFFER_2 = "7010";
    public static final String COLLISION_BOX_TREE = "01800";

    public static final String CREATE_MATERIAL = "1110";
    public static final String READ_INT = "2110";
    public static final String READ_FLOAT = "3110";
    public static final String READ_FLOAT_3 = "4110";
    public static final String TEXTURE_CHUNK = "5110";
    public static final String READ_FLOAT_4 = "6110";

    public static final String PARTICLE = "0900";
    private static final int CHUNK_PARTICLE_SYSTEM = 0x00000900;
    private static final int CHUNK_NAME = 0x00000000;
    private static final int CHUNK_ID = 0x00000001;
    private static final int CHUNK_PERSIST = 0x00000002;
    private static final int CHUNK_EMITTERS = 0x00000800;
    private static final int CHUNK_EMITTER = 0x00000700;
    private static final int CHUNK_EMITTER_NAME = 0x00000016;
    private static final int CHUNK_COLOR_TEXTURE = 0x00000003;
    private static final int CHUNK_BUMP_DEPTH_TEXTURE = 0x00000045;
    private static final int CHUNK_PROPERTIES = 0x00000002;
    private static final int CHUNK_PROPERTY_GROUPS = 0x00000029;
    private static final int CHUNK_PROPERTY_GROUP = 0x00001100;
    private static final int CHUNK_PROPERTY_GROUP_DATA = 0x00001101;
    private static final int CHUNK_TRACKS = 0x00000001;
    private static final int CHUNK_TRACK_PROPERTIES = 0x00000000;
    private static final int CHUNK_TRACK_DATA = 0x00000001;
    private static final int CHUNK_CONNECTIONS = 0x00000036;

    private static final int MINI_FIRST_KEY = 0x02;
    private static final int MINI_LAST_KEY = 0x03;
    private static final int MINI_INTERPOLATION = 0x04;
    private static final int MINI_KEYFRAME_TIME = 0x05;
    private static final int MINI_KEYFRAME_VALUE = 0x02;
    private static final int MINI_DEATH_EMITTER = 0x37;
    private static final int MINI_BIRTH_EMITTER = 0x39;

    private static final long PROGRESS_UPDATE_INTERVAL = 65536; // 64KB
    private long lastProgressUpdate = 0;

    private final boolean debug = Globals.DEBUG;
    private long position = 0;
    private long size = 0;
    private byte[] buffer = null;

    public Component parent = null;

    private AlamoObjectFile aloFile = null;

    private BiConsumer<Long, Long> progressListener;

    private Thread calcDuration = null;
    private double remainingTime = 0;
    private long bytesPerSecond = 0;

    private ActionListener onCancelListener;

    // Options
    public boolean decodeMesh = true;
    public boolean decodeSkeleton = true;

    public static String getHeader(File file) throws IOException {
        InputStream in = new FileInputStream(file);
        byte[] headerBytes = new byte[4];
        int read = in.read(headerBytes);
        in.close();
        if (read != 4) {
            throw new IOException("Could not read 4 bytes for header");
        }
        StringBuilder byte4String = new StringBuilder();
        for (byte byt : headerBytes) {
            byte4String.append(byt);
        }
        return byte4String.toString();
    }

    // -----------
    // 3D Model --
    // -----------

    public AlamoObjectFile parseModel(InputStream in) {
        this.aloFile = new AlamoObjectFile();
        try {
            buffer = IOUtils.toByteArray(in);
            // Close the input stream
            in.close();
        } catch (IOException e) {
            log.error(e);
        }
        this.size = buffer.length;
        if (size == 0) {
            log.error("The Selected File is Empty.");
            return null;
        }
        log.debug("Size: " + size + " bytes");
        if (this.progressListener != null) {
            this.progressListener.accept(0L, size);
        }

        this.calcDuration = new Thread(() -> {
            while (position < size) {
                long tempStartPosition = position;
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    log.error(e);
                    Thread.currentThread().interrupt();
                    break;
                }
                long tempStopPosition = position;
                long startStopDifference = tempStopPosition - tempStartPosition;
                if (startStopDifference > 0) {
                    bytesPerSecond = startStopDifference;
                    long remainingBytes = size - tempStopPosition;
                    remainingTime = (double) remainingBytes / startStopDifference;
                }
            }
        });
        this.calcDuration.setDaemon(true);
        this.calcDuration.start();

        while (position < size) {
            try {
                // Reading the next 4 bytes
                String byte4String = readByteString(4);
                // Cases
                if (byte4String.equals(SKELETON)) {
                    if (decodeSkeleton && aloFile.getBones().isEmpty()) {
                        log.debug("Header for Skeleton detected");
                        aloFile.addBoneCollection(createSkeleton());
                    }
                } else if (byte4String.equals(MESH)) {
                    if (decodeMesh) {
                        log.debug("Header for Mesh detected");
                        position += 4;
                        createMesh();
                    }
                } else if (byte4String.equals(OBJECT_CONNECTION)) {
                    if (decodeMesh) {
                        log.debug("Header for Connections detected");
                        position += 4;
                        readConnectionChunk(aloFile);
                    }
                }
            } catch (IOException e) {
                log.error(e);
            }
        }

        log.debug("Returning Model...");
        return aloFile;
    }

    /* READ CONNECTION */

    private void readConnectionChunk(AlamoObjectFile aloModel) {
        if (aloModel != null) {
            try {
                position += 2;
                int meshIndex = readIntLE();
                position += 2;
                int boneIndex = readIntLE();
                try {
                    MeshChunk chunk = aloModel.getMeshChunks().get(meshIndex);
                    chunk.setConstraintBoneIndex(boneIndex);
                } catch (Exception e2) {
                    log.info("Could not connect the Mesh with index " + meshIndex + " with the Bone");
                }
            } catch (Exception e) {
                log.error(e);
            }
        }
    }

    /* READ MESH */

    private void createMesh() {
        String meshName = "";
        meshName = getMeshName();
        log.debug("Mesh Name: " + meshName);
        MeshChunk mesh = readMeshInfo();
        mesh.setName(meshName);
        aloFile.addMesh(mesh);
    }

    private String getMeshName() {
        position += 4;
        long length = getChunkLength();
        if (length > 1000) {
            log.warning("High Chance of Parsing Failure detected!!! Length: " + length);
        }
        String meshName;
        log.debug("Reading mesh name, length " + length);
        try {
            byte[] nameBytes = readByteArray((int) (length - 1));
            meshName = new String(nameBytes, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error(e);
            meshName = "";
        }
        log.debug("Current Mesh Name: " + meshName);
        position += 1;
        return meshName;
    }

    private MeshChunk readMeshInfo() {
        MeshChunk mesh = new MeshChunk();
        position += 8;
        int nMaterials = 0;
        try {
            nMaterials = readIntLE();
        } catch (IOException e) {
            log.error(e);
        }
        mesh.setMaterialCount(nMaterials);
        // Skipping Bounding Box + unused
        position += 24 + 4;
        // Visibility
        int isHidden = 0;
        try {
            isHidden = readIntLE();
        } catch (IOException e) {
            log.error(e);
        }
        mesh.setVisible(isHidden != 1);
        // Collision
        int hasCollision = 0;
        try {
            hasCollision = readIntLE();
        } catch (IOException e) {
            log.error(e);
        }
        mesh.setCollision(hasCollision == 1);
        // Skipping 88 Bytes
        position += 88;
        int faceOffset = 0;
        for (int i = 0; i < nMaterials; i++) {
            log.debug("Process Material " + i);
            SubMeshChunk subMesh = new SubMeshChunk();

            subMesh.setFaceOffset(faceOffset);
            readMaterialInfoChunk(subMesh);
            readMeshData(subMesh, hasCollision == 1);

            faceOffset += (int) subMesh.getNumberVertices();

            //subMesh.createFaces();
            mesh.addSubMesh(subMesh);
        }
        return mesh;
    }

    private void readMeshData(SubMeshChunk subMesh, boolean hasCollision) {
        position += 4;
        long meshChunkLength = getChunkLength();
        long tempCopyPos = position;
        while (position < (tempCopyPos + meshChunkLength)) {
            try {
                // Skip the last few bytes if 4 or less remaining
                if ((position + 4) >= (tempCopyPos + meshChunkLength)) {
                    position = (tempCopyPos + meshChunkLength);
                    break;
                }

                String activeChunk = readByteString(4);

                if (activeChunk.equals(SUB_MESH_INFORMATION)) {
                    position += 4;
                    subMesh.setExpectedVerticesCount(
                            readIntLE());
                    subMesh.setExpectedFacesCount(
                            readIntLE());
                    position += 120;
                } else if (activeChunk.equals(VERTEX_FORMAT)) {
                    log.debug("Getting Vertex Format");
                    String format = readString();
                    long length = format.length();
                } else if (activeChunk.equals(INDEX_BUFFER)) {
                    position += 4;
                    ArrayList<Integer> indexBuffer = new ArrayList<>(subMesh.getExpectedFacesCount() * 3);
                    log.debug("Processing Face " + subMesh.getExpectedFacesCount() + " * 3 Indices");
                    for (int i = 0; i < subMesh.getExpectedFacesCount(); i++) {
                        int part1 = readShortLE() + subMesh.getFaceOffset();
                        indexBuffer.add(part1);
                        int part2 = readShortLE() + subMesh.getFaceOffset();
                        indexBuffer.add(part2);
                        int part3 = readShortLE() + subMesh.getFaceOffset();
                        indexBuffer.add(part3);
                    }
                    subMesh.setVerticesIndex(indexBuffer);
                } else if (activeChunk.equals(VERTEX_BUFFER_1)) {
                    position += 4;
                    processVertexBuffer(true, subMesh);
                } else if (activeChunk.equals(ANIMATION_MAPPING)) {
                    log.debug("Skipping Animation Mapping");
                    position += 4;
                    // Skip Chunk
                    long chunkLength = getChunkLength();
                    log.debug("Size " + chunkLength);
                    position += chunkLength;
                } else if (activeChunk.equals(VERTEX_BUFFER_2)) {
                    position += 4;
                    processVertexBuffer(false, subMesh);
                } else if (activeChunk.equals(COLLISION_BOX_TREE) && hasCollision) {
                    log.debug("Skipping Collision Box Tree");
                    // Skip Chunk
                    long chunkLength = getChunkLength();
                    log.debug("Collision Size " + chunkLength + " of Mesh " + subMesh.getName());
                    position += chunkLength;
                }
            } catch (IOException e) {
                log.error(e);
            }
        }
    }

    private void processVertexBuffer(boolean legacy, SubMeshChunk subMesh) {
        log.debug("Process Vertex Buffer, vertices " + subMesh.getExpectedVerticesCount());
        try {
            for (int i = 0; i < subMesh.getExpectedVerticesCount(); i++) {
                double coX = readFloatLE();
                double coY = readFloatLE();
                double coZ = readFloatLE();
                subMesh.appendVertice(new Vertice(coX, coY, coZ));
                position += 12;
                // Skip UV
                float[] uv = new float[2];
                uv[0] = readFloatLE();
                uv[1] = readFloatLE();
                subMesh.addToUVMap(uv);
                // Skip 64 Bytes
                position += 64;
                // Check for Legacy, true equals Vertex_Buffer_1, false equals Vertex_Buffer_2
                if (!legacy) {
                    position += 16;
                    subMesh.setVertexType(2);
                } else {
                    subMesh.setVertexType(1);
                }
                // Setting Bone Index
                subMesh.setBoneIndex(readIntLE());
                position += 28;
            }
        } catch (IOException e) {
            log.error(e);
        }
    }

    private void readMaterialInfoChunk(SubMeshChunk subMesh) {
        position += 4;
        long materialChunkLength = getChunkLength();
        long tempCopyPos = position;
        while (position < (tempCopyPos + materialChunkLength)) {
            // Skip the last few bytes if 4 or less remaining
            if ((position + 4) >= (tempCopyPos + materialChunkLength)) {
                position = (tempCopyPos + materialChunkLength);
                break;
            }

            try {
                String activeChunk = readByteString(4);

                if (activeChunk.equals(CREATE_MATERIAL)) {
                    // Reading Shader Name
                    String shaderName = readString();
                    // Creating Material and set Shader
                    MaterialInfo info = new MaterialInfo();
                    info.setShaderName(shaderName);
                    // Set Material to SubMesh
                    subMesh.setMaterialInfo(info);
                } else if (activeChunk.equals(READ_INT)) {
                    // Skip Size
                    position += 4;
                    String name = readStringMiniChunk();
                    // Skip mini header and size
                    position += 2;
                    int value = readIntLE();
                    // Set Material Property (Integer)
                    subMesh.getMaterialInfo().materialProperties.put(name, value);
                } else if (activeChunk.equals(READ_FLOAT)) {
                    // Skip Size
                    position += 4;
                    String name = readStringMiniChunk();
                    // Skip mini header and size
                    position += 2;
                    float value = readFloatLE();
                    // Set Material Property (Float)
                    subMesh.getMaterialInfo().materialProperties.put(name, value);
                } else if (activeChunk.equals(READ_FLOAT_3)) {
                    // Skip Size
                    position += 4;
                    String name = readStringMiniChunk();
                    // Skip mini header and size
                    position += 2;
                    float value1 = readFloatLE();
                    float value2 = readFloatLE();
                    float value3 = readFloatLE();
                    // Set Material Property (Float3)
                    subMesh.getMaterialInfo().materialProperties.put(name, new float[]{value1, value2, value3});
                } else if (activeChunk.equals(TEXTURE_CHUNK)) {
                    // Skip chunk size and child header
                    position += 5;
                    // Get Function Name String length
                    byte length = readByte();
                    String textureFunctionName = readString(length);
                    // Skip child header
                    position += 1;
                    // Get Texture String length
                    length = readByte();
                    String textureName = readString(length);
                    // Replace texture extension with .dds
                    if (!textureName.equals("None"))
                        textureName = textureName.substring(0, textureName.length() - 4) + ".dds";
                    subMesh.getMaterialInfo().materialProperties.put(textureFunctionName, textureName);
                } else if (activeChunk.equals(READ_FLOAT_4)) {
                    // Skip Size
                    position += 4;
                    String name = readStringMiniChunk();
                    // Skip mini header and size
                    position += 2;
                    float value1 = readFloatLE();
                    float value2 = readFloatLE();
                    float value3 = readFloatLE();
                    float value4 = readFloatLE();
                    // Set Material Property (Float4)
                    subMesh.getMaterialInfo().materialProperties.put(name, new float[]{value1, value2, value3, value4});
                }
            } catch (Exception e) {
                log.error(e);
            }
        }

        log.debug("Material Info " + subMesh.getMaterialInfo().toString());
    }

    /* READ SKELETON */

    private ArrayList<Bone> createSkeleton() {
        ArrayList<Bone> bones = new ArrayList<>();
        position += 4;
        int boneCount = getBoneCount();
        for (int i = 0; i < boneCount; i++) {
            log.debug("Processing Bone " + i);
            bones.add(processBone());
        }
        return bones;
    }

    private Bone processBone() {
        position += 12;
        String name = "";
        log.debug("Getting Bone Names");
        name = readString();
        Bone bone = new Bone(name, aloFile);
        position += 8;
        // Transform Parameters
        try {
            // Get Index of Parent Bone
            int parentIndex = readIntLE();
            bone.setParentIndex(parentIndex);
            // Skip Visibility and Billboarding
            position += 8;
            // 4x3 Matrix (row-wise)
            double[] matrix = new double[12];
            for (int i = 0; i < 12; i++) {
                matrix[i] = readFloatLE();
            }

            // The matrix is stored row wise
            // Row 0: [m00, m01, m02, tx] = matrix[0..3]
            // Row 1: [m10, m11, m12, ty] = matrix[4..7]
            // Row 2: [m20, m21, m22, tz] = matrix[8..11]
            // The matrix created here is in [row][column] order
            double[][] rM = new double[3][3];
            rM[0][0] = matrix[0];   // Row 0, Col 0
            rM[0][1] = matrix[1];   // Row 0, Col 1
            rM[0][2] = matrix[2];   // Row 0, Col 2
            rM[1][0] = matrix[4];   // Row 1, Col 0
            rM[1][1] = matrix[5];   // Row 1, Col 1
            rM[1][2] = matrix[6];   // Row 1, Col 2
            rM[2][0] = matrix[8];   // Row 2, Col 0
            rM[2][1] = matrix[9];   // Row 2, Col 1
            rM[2][2] = matrix[10];  // Row 2, Col 2

            // Not needed
            // bone.setRotationMatrix(rM);

            //////////////////////////////////////
            // Get X,Y,Z Rotation from Matrix:  //
            // Can give incorrect results don't //
            // rely on it.						//
            //////////////////////////////////////

            // Calculate Quaternion from Matrix
            Quaternion q = CustomMath.matrixToQuaternion(rM);
            // Calculate Angles from Quaternion
            double[] angles = CustomMath.quaternionToEuler(q);
            // Convert to Degree Format and set Variables
            bone.setXRotation(angles[0] * 180 / Math.PI);
            bone.setYRotation(angles[1] * 180 / Math.PI);
            bone.setZRotation(angles[2] * 180 / Math.PI);

            // Translation (4th column of every row)
            double[] translation = {matrix[3], matrix[7], matrix[11], 1};
            bone.setTranslation(translation);

            // Compute Full Matrix
            double[][] fullMatrix = new double[4][4];
            fullMatrix[0] = new double[]{matrix[0], matrix[1], matrix[2], matrix[3]};
            fullMatrix[1] = new double[]{matrix[4], matrix[5], matrix[6], matrix[7]};
            fullMatrix[2] = new double[]{matrix[8], matrix[9], matrix[10], matrix[11]};
            fullMatrix[3] = new double[]{0, 0, 0, 1};
            bone.setRotationMatrix(fullMatrix);
            log.debug("Rotation of Bone " + bone.getName() + ": " + bone.getRotationTransform());
        } catch (IOException e) {
            log.error(e);
        }
        return bone;
    }

    private String readString() {
        StringBuilder result = new StringBuilder();
        try {
            int length = readIntLE();
            if (length <= 1000 && length > 0) {
                log.debug("Read string of length " + length);
                byte[] stringBytes = readByteArray(length - 1);
                result.append(new String(stringBytes, StandardCharsets.UTF_8));
                position += 1;
            }
        } catch (IOException e) {
            log.error(e);
        }
        return result.toString();
    }

    private String readString(byte length) {
        StringBuilder result = new StringBuilder();
        try {
            if (length > 0) {
                log.debug("Read string of length " + length);
                byte[] stringBytes = readByteArray(length - 1);
                result.append(new String(stringBytes, StandardCharsets.UTF_8));
                position += 1;
            }
        } catch (IOException e) {
            log.error(e);
        }
        return result.toString();
    }

    private String readStringMiniChunk() {
        position += 1;
        StringBuilder result = new StringBuilder();
        try {
            int length = readByte();
            if (length > 0) {
                log.debug("Read string of length " + length);
                byte[] stringBytes = readByteArray(length - 1);
                result.append(new String(stringBytes, StandardCharsets.UTF_8));
                position += 1;
            }
        } catch (IOException e) {
            log.error(e);
        }
        return result.toString();
    }

    private int getBoneCount() {
        position += 8;
        int result = 0;
        try {
            /*
             * CAUTION! getInt() is needed because we only have 4 bytes which are 32 bits
             * and a Long needs 64 bits if we use getLong() it will result in an Underflow
             * Exception
             */
            result = readIntLE();
        } catch (Exception e) {
            log.error(e);
        }
        position += 124;
        return result;
    }

    // -----------
    // Particle --
    // -----------

    /**
     * Parses a particle file from an input stream.
     */
    public ParticleFile parseParticle(InputStream in) throws IOException {
        buffer = IOUtils.toByteArray(in);
        in.close();

        size = buffer.length;
        if (size == 0) {
            throw new IOException("Empty particle file");
        }

        log.debug("Parsing particle file: " + size + " bytes");
        if (progressListener != null) {
            progressListener.accept(0L, size);
        }

        String header = readByteString(4);
        if (!header.equals(PARTICLE)) {
            throw new IOException(String.format("Invalid particle file header: %s (expected %s)",
                    header, PARTICLE));
        }

        long containerLength = getChunkLength();
        ParticleFile particleFile = parseParticleSystem();

        if (progressListener != null) {
            progressListener.accept(size, size);
        }

        return particleFile;
    }

    /**
     * Parses the particle system container.
     */
    private ParticleFile parseParticleSystem() throws IOException {
        ParticleFile file = new ParticleFile();

        while (position < size) {
            int chunkId = readIntLE();

            switch (chunkId) {
                case CHUNK_NAME -> file.setName(readStringChunk());
                case CHUNK_ID -> file.setId(readIntChunk());
                case CHUNK_PERSIST -> file.setPersist(readByteChunk() != 0);
                case CHUNK_EMITTERS -> parseEmittersContainer(file);
                default -> skipChunk();
            }
        }

        return file;
    }

    /**
     * Parses the emitters container.
     */
    private void parseEmittersContainer(ParticleFile file) throws IOException {
        long containerLength = getChunkLength();
        long containerEnd = position + containerLength;

        while (position < containerEnd) {
            int chunkId = readIntLE();

            if (chunkId == CHUNK_EMITTER) {
                file.addEmitter(parseEmitter());
            } else {
                skipChunk();
            }
        }
    }

    /**
     * Parses a single emitter.
     */
    private ParticleEmitter parseEmitter() throws IOException {
        long emitterLength = getChunkLength();
        long emitterEnd = position + emitterLength;

        ParticleEmitter emitter = new ParticleEmitter();

        while (position < emitterEnd) {
            int chunkId = readIntLE();

            switch (chunkId) {
                case CHUNK_EMITTER_NAME -> emitter.setName(readStringChunk());
                case CHUNK_COLOR_TEXTURE -> emitter.setColorTexture(readStringChunk());
                case CHUNK_BUMP_DEPTH_TEXTURE -> emitter.setBumpDepthTexture(readStringChunk());
                case CHUNK_PROPERTIES -> emitter.setProperties(parseProperties());
                case CHUNK_PROPERTY_GROUPS -> emitter.setPropertyGroups(parsePropertyGroups());
                case CHUNK_TRACKS -> emitter.setTracks(parseTracks());
                case CHUNK_CONNECTIONS -> emitter.setConnections(parseConnections());
                default -> skipChunk();
            }
        }

        return emitter;
    }

    /**
     * Parses emitter properties (45+ fields). Properties are stored as mini-chunks: [1 byte ID][1 byte length][data]
     */
    private EmitterProperties parseProperties() throws IOException {
        long propsLength = getChunkLength();
        long propsEnd = position + propsLength;

        EmitterProperties props = new EmitterProperties();

        while (position < propsEnd) {
            if (position + 2 > propsEnd) break;

            int miniChunkId = readByte() & 0xFF;
            int dataLength = readByte() & 0xFF;

            switch (miniChunkId) {
                case 0x04 -> props.setShader(readIntLE());
                case 0x05 -> props.setNumAdditionalVertices(readIntLE());
                case 0x07 -> props.setInBursts(readByte() != 0);
                case 0x08 -> props.setLinkToSystem(readByte() != 0);
                case 0x09 -> props.setInwardSpeed(readVector3());
                case 0x0A -> props.setAcceleration(readVector3());
                case 0x0B -> props.setOutwardAcceleration(readFloatLE());
                case 0x0C -> props.setGravity(readFloatLE());
                case 0x0F -> props.setLifetime(readFloatLE());
                case 0x10 -> props.setNumTextureElements(readIntLE());
                case 0x12 -> props.setRandomizedScale(readFloatLE());
                case 0x13 -> props.setRandomizedLifetime(readFloatLE());
                case 0x14 -> props.setIndex(readIntLE());
                case 0x17 -> props.setRandomizedRotation(readFloatLE());
                case 0x23 -> props.setRotationDirection(readByte());
                case 0x24 -> props.setInitialDelay(readFloatLE());
                case 0x25 -> props.setBurstDelay(readFloatLE());
                case 0x26 -> props.setNumParticlesPerBurst(readIntLE());
                case 0x27 -> props.setNumBursts(readIntLE());
                case 0x28 -> props.setEmitterSpeedMult(readFloatLE());
                case 0x2A -> props.setNumParticlesPerSecond(readIntLE());
                case 0x2C -> props.setRandomizedColor(readVector4());
                case 0x2D -> props.setRandomizedIsGrayscale(readByte() != 0);
                case 0x2E -> props.setNotBillboarded(readByte() != 0);
                case 0x2F -> props.setGroundInteraction(readIntLE());
                case 0x30 -> props.setBounciness(readFloatLE());
                case 0x31 -> props.setAffectedByWind(readByte() != 0);
                case 0x32 -> props.setFreezeTime(readFloatLE());
                case 0x33 -> props.setSkipTime(readFloatLE());
                case 0x34 -> props.setEmitMode(readIntLE());
                case 0x35 -> props.setObjectSpaceAcceleration(readByte() != 0);
                case 0x3B -> props.setHeatParticle(readByte() != 0);
                case 0x3C -> props.setEmitOffset(readFloatLE());
                case 0x3D -> props.setWeatherParticle(readByte() != 0);
                case 0x3F -> props.setWeatherCubeSize(readFloatLE());
                case 0x40 -> props.setWeatherFadeoutDistance(readFloatLE());
                case 0x41 -> props.setHasTail(readByte() != 0);
                case 0x42 -> props.setTailSize(readFloatLE());
                case 0x43 -> props.setUseEmitterSpeedMult(readByte() != 0);
                case 0x44 -> props.setWindDisturbance(readByte() != 0);
                case 0x46 -> props.setNoDepthTest(readByte() != 0);
                case 0x47 -> props.setWeatherCubeDistance(readFloatLE());
                case 0x48 -> props.setRandomizedRotationDirection(readByte() != 0);
                default -> {
                    // Skip unknown property by advancing position by dataLength
                    position += dataLength;
                    /*log.warning("Unknown property mini-chunk: 0x%s (%d) length=%s at position %d".formatted(
                            Integer.toHexString(miniChunkId), miniChunkId,
                            dataLength,
                            position - dataLength - 2
                    ));*/
                }
            }
        }

        return props;
    }

    /**
     * Parses property groups (position, initial speed, lifetime).
     */
    private PropertyGroupSet parsePropertyGroups() throws IOException {
        long groupsLength = getChunkLength();
        long groupsEnd = position + groupsLength;

        PropertyGroupSet groupSet = new PropertyGroupSet();
        int index = 0;

        while (position < groupsEnd) {
            int chunkId = readIntLE();

            if (chunkId == CHUNK_PROPERTY_GROUP) {
                PropertyGroup group = parsePropertyGroup();
                if (index == 0) groupSet.setInitialSpeed(group);
                else if (index == 2) groupSet.setPosition(group);
                index++;
            } else {
                skipChunk();
            }
        }

        return groupSet;
    }

    /**
     * Parses a single property group.
     */
    private PropertyGroup parsePropertyGroup() throws IOException {
        long groupLength = getChunkLength();
        long groupEnd = position + groupLength;

        PropertyGroup group = null;

        while (position < groupEnd) {
            int chunkId = readIntLE();

            if (chunkId == CHUNK_PROPERTY_GROUP_DATA) {
                long dataLength = getChunkLength();
                int type = readIntLE();

                float minX = readFloatLE();
                float minY = readFloatLE();
                float minZ = readFloatLE();
                float maxX = readFloatLE();
                float maxY = readFloatLE();
                float maxZ = readFloatLE();
                float sideLength = readFloatLE();
                float sphereRadius = readFloatLE();
                int sphereEdge = readIntLE();
                float cylinderRadius = readFloatLE();
                int cylinderEdge = readIntLE();
                float cylinderHeight = readFloatLE();
                float valX = readFloatLE();
                float valY = readFloatLE();
                float valZ = readFloatLE();

                group = switch (type) {
                    case 0 -> new ExactPropertyGroup(new Vector3f(valX, valY, valZ));
                    case 1 -> new BoxPropertyGroup(
                            new Vector3f(minX, minY, minZ),
                            new Vector3f(maxX, maxY, maxZ)
                    );
                    case 2 -> new CubePropertyGroup(sideLength);
                    case 3 -> new SpherePropertyGroup(sphereRadius, sphereEdge != 0);
                    case 4 -> new CylinderPropertyGroup(cylinderRadius, cylinderHeight, cylinderEdge != 0);
                    default -> throw new IOException("Unknown property group type: " + type);
                };
            } else {
                skipChunk();
            }
        }

        return group;
    }

    /**
     * Parses all 7 tracks.
     */
    private TrackSet parseTracks() throws IOException {
        long tracksLength = getChunkLength();

        TrackSet trackSet = new TrackSet();

        for (int index = 0; index < 7; index++) {
            position += 4; // Skip header
            Track<?> track = parseTrack(index);
            switch (index) {
                case 0 -> trackSet.setRed((ColorTrack) track);
                case 1 -> trackSet.setGreen((ColorTrack) track);
                case 2 -> trackSet.setBlue((ColorTrack) track);
                case 3 -> trackSet.setAlpha((ColorTrack) track);
                case 4 -> trackSet.setScale((FloatTrack) track);
                case 5 -> trackSet.setTextureIndex((FloatTrack) track);
                case 6 -> trackSet.setRotationSpeed((FloatTrack) track);
            }
        }

        return trackSet;
    }

    /**
     * Parses a single track (color or float).
     */
    private Track<?> parseTrack(int trackIndex) throws IOException {
        long trackLength = getChunkLength();

        boolean isColorTrack = trackIndex < 4;
        Track<?> track = isColorTrack ? new ColorTrack() : new FloatTrack();

        // First Key
        position += 2; // Skip mini chunk header and length
        if (isColorTrack) {
            ((ColorTrack) track).setFirstKey(readByte() & 0xFF);
        } else {
            ((FloatTrack) track).setFirstKey(readFloatLE());
        }
        // Last Key
        position += 2; // Skip mini chunk header and length
        if (isColorTrack) {
            ((ColorTrack) track).setLastKey(readByte() & 0xFF);
        } else {
            ((FloatTrack) track).setLastKey(readFloatLE());
        }
        // Interpolation
        position += 2; // Skip mini chunk header and length
        track.setInterpolation(InterpolationType.fromId(readIntLE()));

        // Length Color: 2 + 1 + 2 + 1 + 2 + 4 = 12 bytes
        // Length Scalar: 2 + 4 + 2 + 4 + 2 + 4 = 18 bytes

        int subChunkId = readIntLE();
        if (subChunkId == CHUNK_TRACK_DATA) {
            parseKeyframes(track, isColorTrack);
        }

        return track;
    }

    /**
     * Parses keyframes for a track.
     */
    @SuppressWarnings("unchecked")
    private void parseKeyframes(Track<?> track, boolean isColorTrack) throws IOException {
        long dataLength = getChunkLength();
        long dataEnd = position + dataLength;

        while (position < dataEnd) {
            int miniChunkId = readByte() & 0xFF;
            int miniLength = getMiniChunkLength();

            float time = 0;
            Number value = 0;

            if (miniChunkId == MINI_KEYFRAME_TIME) {
                value = readIntLE();
                time = readFloatLE();
            }

            if (isColorTrack) {
                ((Track<Integer>) track).addKeyframe(new Keyframe<>(time, value.intValue()));
            } else {
                ((Track<Float>) track).addKeyframe(new Keyframe<>(time, Float.intBitsToFloat(value.intValue())));
            }
        }
    }

    /**
     * Parses emitter connections.
     */
    private EmitterConnections parseConnections() throws IOException {
        long connectionsLength = getChunkLength();
        long connectionsEnd = position + connectionsLength;

        EmitterConnections connections = new EmitterConnections();

        while (position < connectionsEnd) {
            int miniChunkId = readByte() & 0xFF;
            int dataLength = getMiniChunkLength();

            switch (miniChunkId) {
                case MINI_DEATH_EMITTER -> connections.setDeathEmitterIndex(readIntLE());
                case MINI_BIRTH_EMITTER -> connections.setBirthEmitterIndex(readIntLE());
                default -> position += dataLength;
            }
        }

        return connections;
    }

    private String readStringChunk() throws IOException {
        long length = getChunkLength();
        if (length <= 0) return "";
        byte[] bytes = readByteArray((int) (length - 1));
        position += 1; // null terminator
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private int readIntChunk() throws IOException {
        getChunkLength();
        return readIntLE();
    }

    private byte readByteChunk() throws IOException {
        getChunkLength();
        return readByte();
    }

    private Vector3f readVector3() throws IOException {
        return new Vector3f(readFloatLE(), readFloatLE(), readFloatLE());
    }

    private Vector4f readVector4() throws IOException {
        return new Vector4f(readFloatLE(), readFloatLE(), readFloatLE(), readFloatLE());
    }

    private void skipChunk() {
        long length = getChunkLength();
        position += length;
    }

    // ------------------
    // Generic Methods --
    // ------------------

    /**
     * Gets the length of the chunk, in bytes. Including the 4 chunk length bytes as well.
     *
     * @return long
     */
    private long getChunkLength() {
        long length = 0;
        try {
            // length = readLongLE();
            length = ByteBuffer.wrap(readByteArray(4, 8)).order(ByteOrder.LITTLE_ENDIAN).getLong();
        } catch (IOException e) {
            log.error(e);
        }
        if (length >= 2147483648L) {
            length -= 2147483648L;
        }
        return length;
    }

    private int getMiniChunkLength() {
        int length = 0;
        try {
            length = ByteBuffer.wrap(readByteArray(1, 4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        } catch (IOException e) {
            log.error(e);
        }
        return Math.clamp(length, 0, 255);
    }

    public static void print4x4Matrix(double[] matrix) {
        log.debug(matrix[0] + "," + matrix[4] + "," + matrix[8] + ",0");
        log.debug(matrix[1] + "," + matrix[5] + "," + matrix[9] + ",0");
        log.debug(matrix[2] + "," + matrix[6] + "," + matrix[10] + ",0");
        log.debug(matrix[3] + "," + matrix[7] + "," + matrix[11] + ",1");
    }

    private void dumpContent(int length) {
        for (int i = 0; i < length; i += 16) {
            System.out.printf("%04X: ", i);
            for (int j = 0; j < 16 && i + j < length; j++) {
                System.out.printf("%02X ", buffer[(int) position + (i + j)] & 0xFF);
            }
            System.out.println();
        }
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private byte[] readByteArray(int readLength, int arrayLength) throws IOException {
        byte[] bytes = readByteArray(readLength);
        byte[] bytesLength = new byte[arrayLength];
        if (readLength >= 0) System.arraycopy(bytes, 0, bytesLength, 0, readLength);
        if (readLength < arrayLength) {
            Arrays.fill(bytesLength, readLength, arrayLength, (byte) 0);
        }
        return bytesLength;
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private String readByteString(int length) throws IOException {
        StringBuilder byte4String = new StringBuilder(length);
        byte[] byteArray = readByteArray(length);
        for (byte byt : byteArray) {
            byte4String.append(byt);
        }
        return byte4String.toString();
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private byte[] readByteArray(int length) throws IOException {
        byte[] result = new byte[length];
        long endPosition = Math.min(position + length, size);
        long actualLength = endPosition - position;
        if (actualLength > 0) {
            System.arraycopy(buffer, (int) position, result, 0, (int) actualLength);
        }
        position += length;

        // Only update every interval to avoid too many calls, which may slow down the parsing process
        if (this.progressListener != null && (position - lastProgressUpdate) >= PROGRESS_UPDATE_INTERVAL) {
            this.progressListener.accept(position, size);
            lastProgressUpdate = position;
        }
        // Final update when reaching the end
        if (actualLength < length) {
            log.debug("End of File is reached. Position: " + position + "/" + size);
            if (this.progressListener != null) {
                this.progressListener.accept(size, size);
                lastProgressUpdate = size;
            }
        }
        return result;
    }

    private int readIntLE() throws IOException {
        if (position + 4 > size) {
            throw new IOException("EOF at position " + position);
        }

        int value = ((buffer[(int) position] & 0xFF)) |
                ((buffer[(int) position + 1] & 0xFF) << 8) |
                ((buffer[(int) position + 2] & 0xFF) << 16) |
                ((buffer[(int) position + 3] & 0xFF) << 24);
        position += 4;

        // Progress Update hier statt in readByteArray
        if (this.progressListener != null && (position - lastProgressUpdate) >= PROGRESS_UPDATE_INTERVAL) {
            this.progressListener.accept(position, size);
            lastProgressUpdate = position;
        }

        return value;
    }

    private int readShortLE() throws IOException {
        if (position + 2 > size) {
            throw new IOException("EOF at position " + position);
        }

        int value = ((buffer[(int) position] & 0xFF)) |
                ((buffer[(int) position + 1] & 0xFF) << 8);
        position += 2;

        if (this.progressListener != null && (position - lastProgressUpdate) >= PROGRESS_UPDATE_INTERVAL) {
            this.progressListener.accept(position, size);
            lastProgressUpdate = position;
        }

        return value;
    }

    private long readLongLE() throws IOException {
        if (position + 4 > size) {
            throw new IOException("EOF at position " + position);
        }

        long value = readIntLE();
        position += 4;

        if (this.progressListener != null && (position - lastProgressUpdate) >= PROGRESS_UPDATE_INTERVAL) {
            this.progressListener.accept(position, size);
            lastProgressUpdate = position;
        }

        return value;
    }

    private float readFloatLE() throws IOException {
        return Float.intBitsToFloat(readIntLE());
    }

    private byte readByte() throws IOException {
        if (position >= size) {
            throw new IOException("EOF at position " + position);
        }
        byte value = buffer[(int) position++];

        if (this.progressListener != null && (position - lastProgressUpdate) >= PROGRESS_UPDATE_INTERVAL) {
            this.progressListener.accept(position, size);
            lastProgressUpdate = position;
        }

        return value;
    }

    // ---------
    // Getter --
    // ---------

    public long getSize() {
        return this.size;
    }

    public long getPosition() {
        return this.position;
    }

    public ActionListener getOnCancelListener() {
        return onCancelListener;
    }

    public Thread getCalcDuration() {
        return calcDuration;
    }

    // ---------
    // Setter --
    // ---------

    public void setOnCancelListener(ActionListener onCancelListener) {
        this.onCancelListener = onCancelListener;
    }

    public void setProgressListener(BiConsumer<Long, Long> listener) {
        this.progressListener = listener;
    }

    public void setCalcDuration(Thread calcDuration) {
        this.calcDuration = calcDuration;
    }
}
