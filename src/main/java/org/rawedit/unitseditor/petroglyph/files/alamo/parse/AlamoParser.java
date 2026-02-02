package org.rawedit.unitseditor.petroglyph.files.alamo.parse;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.math3.complex.Quaternion;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.MaterialInfo;
import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.vertice.Vertice;
import org.rawedit.unitseditor.util.CustomMath;

import java.awt.Component;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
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

    private long position = 0;
    private long size = 0;
    private byte[] buffer = null;
    private boolean debug = Globals.DEBUG;

    private String fileName = "NA";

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

    public AlamoObjectFile parse(InputStream in) {
        this.aloFile = new AlamoObjectFile();
        File file = getFileFromStream(in);
        fileName = file.getName();
        try {
            buffer = FileUtils.readFileToByteArray(file);
        } catch (IOException e1) {
            log.error(e1);
        }
        long size = file.length();
        this.size = size;
        if (size == 0) {
            log.error("The Selected File is Empty.");
            return null;
        }
        log.debug("Size: " + size + " bytes");
        if (this.progressListener != null) {
            this.progressListener.accept(0L, size);
        }

        this.calcDuration = new Thread(new Runnable() {
            @Override
            public void run() {
                while (position < size) {
                    long tempStartPosition = position;
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        log.error(e);
                    }
                    long tempStopPosition = position;
                    long startStopDifference = tempStopPosition - tempStartPosition;
                    bytesPerSecond = startStopDifference;
                    long remainingBytes = size - tempStopPosition;
                    remainingTime = (double) remainingBytes / startStopDifference;
                }
            }
        });
        this.calcDuration.start();

        while (position < size) {
            try {
                // Reading the next 4 bytes
                String byte4String = readByteString(4);
                // Cases
                if (byte4String.equals(SKELETON)) {
                    if (decodeSkeleton && aloFile.getBones().isEmpty()) {
                        log.message("Header for Skeleton detected");
                        aloFile.addBoneCollection(createSkeleton(file));
                    }
                } else if (byte4String.equals(MESH)) {
                    if (decodeMesh) {
                        log.message("Header for Mesh detected");
                        position += 4;
                        createMesh();
                    }
                } else if (byte4String.equals(OBJECT_CONNECTION)) {
                    if (decodeMesh) {
                        log.message("Header for Connections detected");
                        position += 4;
                        readConnectionChunk(aloFile);
                    }
                }
            } catch (IOException e) {
                log.error(e);
            }
        }

        // Delete Temporary File
        if (file.exists()) {
            if (!file.delete()) {
                log.error("Failed to delete temporary file");
            } else {
                try {
                    in.close();
                } catch (IOException e) {
                    log.error(e);
                }
            }
        }

        log.debug("Returning Model...");
        return aloFile;
    }

    /* READ CONNECTION */

    private void readConnectionChunk(AlamoObjectFile aloModel) {
        if (aloModel != null) {
            int meshIndex = 0;
            try {
                position += 2;
                meshIndex = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
                position += 2;
                int boneIndex = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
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
            log.warning("High Chance of Parsing Failure detected!!!");
        }
        StringBuilder meshName = new StringBuilder();
        for (int i = 0; i < length - 1; i++) {
            log.debug("Get Mesh Name step " + i + "/" + length);
            try {
                meshName.append(new String(readByteArray(1)));
            } catch (IOException e) {
                log.error(e);
            }
            log.debug("Current Mesh Name: " + meshName);
        }
        position += 1;
        return meshName.toString();
    }

    private MeshChunk readMeshInfo() {
        MeshChunk mesh = new MeshChunk();
        position += 8;
        int nMaterials = 0;
        try {
            nMaterials = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        } catch (IOException e) {
            log.error(e);
        }
        mesh.setMaterialCount(nMaterials);
        // Skipping Bounding Box + unused
        position += 24 + 4;
        // Visibility
        int isHidden = 0;
        try {
            isHidden = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        } catch (IOException e) {
            log.error(e);
        }
        mesh.setVisible(isHidden != 1);
        // Collision
        int hasCollision = 0;
        try {
            hasCollision = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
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
            log.debug("Mesh While Loop: Position " + position + "/" + (tempCopyPos + meshChunkLength));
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
                            ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt());
                    subMesh.setExpectedFacesCount(
                            ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt());
                    position += 120;
                } else if (activeChunk.equals(VERTEX_FORMAT)) {
                    log.debug("Getting Vertex Format");
                    String format = readString();
                    long length = format.length();
                } else if (activeChunk.equals(INDEX_BUFFER)) {
                    position += 4;
                    ArrayList<Integer> indexBuffer = new ArrayList<>();
                    for (int i = 0; i < subMesh.getExpectedFacesCount(); i++) {
                        log.debug("Process Face " + i);
                        int part1 = ByteBuffer.wrap(readByteArray(2, 4)).order(ByteOrder.LITTLE_ENDIAN).getInt() + subMesh.getFaceOffset();
                        indexBuffer.add(part1);
                        int part2 = ByteBuffer.wrap(readByteArray(2, 4)).order(ByteOrder.LITTLE_ENDIAN).getInt() + subMesh.getFaceOffset();
                        indexBuffer.add(part2);
                        int part3 = ByteBuffer.wrap(readByteArray(2, 4)).order(ByteOrder.LITTLE_ENDIAN).getInt() + subMesh.getFaceOffset();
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
        for (int i = 0; i < subMesh.getExpectedVerticesCount(); i++) {
            log.debug("Process Vertex Buffer, vertex: " + i);
            try {
                double coX = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                double coY = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                double coZ = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                subMesh.appendVertice(new Vertice(coX, coY, coZ));
                position += 12;
                // Skip UV
                float[] uv = new float[2];
                uv[0] = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                uv[1] = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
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
                subMesh.setBoneIndex(ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt());
                position += 28;
            } catch (IOException e) {
                log.error(e);
            }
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
                    int value = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
                    // Set Material Property (Integer)
                    subMesh.getMaterialInfo().materialProperties.put(name, value);
                } else if (activeChunk.equals(READ_FLOAT)) {
                    // Skip Size
                    position += 4;
                    String name = readStringMiniChunk();
                    // Skip mini header and size
                    position += 2;
                    float value = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    // Set Material Property (Float)
                    subMesh.getMaterialInfo().materialProperties.put(name, value);
                } else if (activeChunk.equals(READ_FLOAT_3)) {
                    // Skip Size
                    position += 4;
                    String name = readStringMiniChunk();
                    // Skip mini header and size
                    position += 2;
                    float value1 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    float value2 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    float value3 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    // Set Material Property (Float3)
                    subMesh.getMaterialInfo().materialProperties.put(name, new float[]{value1, value2, value3});
                } else if (activeChunk.equals(TEXTURE_CHUNK)) {
                    // Skip chunk size and child header
                    position += 5;
                    // Get Function Name String length
                    byte length = ByteBuffer.wrap(readByteArray(1)).order(ByteOrder.LITTLE_ENDIAN).get();
                    String textureFunctionName = readString(length);
                    // Skip child header
                    position += 1;
                    // Get Texture String length
                    length = ByteBuffer.wrap(readByteArray(1)).order(ByteOrder.LITTLE_ENDIAN).get();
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
                    float value1 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    float value2 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    float value3 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
                    float value4 = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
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

    private ArrayList<Bone> createSkeleton(File file) {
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
            int parentIndex = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
            bone.setParentIndex(parentIndex);
            // Skip Visibility and Billboarding
            position += 8;
            // 4x3 Matrix (row-wise)
            double[] matrix = new double[12];
            for (int i = 0; i < 12; i++) {
                matrix[i] = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getFloat();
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
            int length = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
            if (length <= 1000) {
                for (int i = 0; i < length - 1; i++) {
                    log.debug("Read string " + i + "/" + length);
                    result.append(new String(readByteArray(1)));
                }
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
            if (length <= 1000) {
                for (byte b = 0; b < length - 1; b++) {
                    log.debug("Read string " + b + "/" + length);
                    result.append(new String(readByteArray(1)));
                }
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
            int length = ByteBuffer.wrap(readByteArray(1)).order(ByteOrder.LITTLE_ENDIAN).get();
            if (length <= 1000) {
                for (int i = 0; i < length - 1; i++) {
                    log.debug("Read string " + i + "/" + length);
                    result.append(new String(readByteArray(1)));
                }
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
            result = ByteBuffer.wrap(readByteArray(4)).order(ByteOrder.LITTLE_ENDIAN).getInt();
        } catch (Exception e) {
            log.error(e);
        }
        position += 124;
        return result;
    }

    /* BASIC */

    private long getChunkLength() {
        long length = 0;
        try {
            length = ByteBuffer.wrap(readByteArray(4, 8)).order(ByteOrder.LITTLE_ENDIAN).getLong();
        } catch (IOException e) {
            log.error(e);
        }
        if (length >= 2147483648L) {
            length -= 2147483648L;
        }
        return length;
    }

    public static File getFileFromStream(InputStream in) {
        File tempFile;
        try {
            tempFile = File.createTempFile("tempALO", ".alo");
            tempFile.deleteOnExit();
            FileOutputStream out = new FileOutputStream(tempFile);
            IOUtils.copy(in, out);
            out.close();
            return tempFile;
        } catch (Exception e) {
            log.error(e);
            return null;
        }
    }

    public static void print4x4Matrix(double[] matrix) {
        log.debug(matrix[0] + "," + matrix[4] + "," + matrix[8] + ",0");
        log.debug(matrix[1] + "," + matrix[5] + "," + matrix[9] + ",0");
        log.debug(matrix[2] + "," + matrix[6] + "," + matrix[10] + ",0");
        log.debug(matrix[3] + "," + matrix[7] + "," + matrix[11] + ",1");
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private byte[] readByteArray(int readLength, int arrayLength) throws IOException {
        byte[] bytes = readByteArray(readLength);
        byte[] bytesLength = new byte[arrayLength];
        if (readLength >= 0) System.arraycopy(bytes, 0, bytesLength, 0, readLength);
        for (int i = readLength; i < arrayLength; i++) {
            bytesLength[i] = 0;
        }
        return bytesLength;
    }

    /*
     * CAUTION: Reading also adds @length to the position
     */
    private String readByteString(int length) throws IOException {
        StringBuilder byte4String = new StringBuilder();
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
        byte[] byte4String = new byte[length];
        for (long i = position; i < position + length; i++) {
            if (i >= size) {
                log.debug("End of File is reached, so aborting. Position: " + position + "/" + size);
                position += length;

                return byte4String;
            }
            if (this.progressListener != null) {
                this.progressListener.accept(position, size);
            }
            byte4String[(int) (i - position)] = buffer[(int) i];
        }
        position += length;
        return byte4String;
    }

    public long getSize() {
        return this.size;
    }

    public long getPosition() {
        return this.position;
    }

    public ActionListener getOnCancelListener() {
        return onCancelListener;
    }

    public void setOnCancelListener(ActionListener onCancelListener) {
        this.onCancelListener = onCancelListener;
    }

    public void setProgressListener(BiConsumer<Long, Long> listener) {
        this.progressListener = listener;
    }

    public Thread getCalcDuration() {
        return calcDuration;
    }

    public void setCalcDuration(Thread calcDuration) {
        this.calcDuration = calcDuration;
    }

}
