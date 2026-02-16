package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import javafx.geometry.Point2D;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.vertice.Vertice;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts Alamo (ALO) model data into OpenGL-compatible mesh data.
 * <p>
 * This utility translates the raw ALO structures (mesh chunks, sub-meshes, bones, UV coordinates, indices) into the
 * internal GLMeshData representation used by the renderer. The converter handles bone transforms (including parent
 * hierarchies), coordinate system adjustments and normal computation.
 */
public class AloToGLConverter {

    /**
     * Converts a full ALO model into a list of GLMeshData objects ready for GPU upload.
     *
     * @param aloFile parsed AlamoObjectFile instance
     *
     * @return list of GLMeshData entries representing visible meshes
     */
    public static List<GLMeshData> convertModel(AlamoObjectFile aloFile) {
        List<GLMeshData> glMeshes = new ArrayList<>();

        for (MeshChunk meshChunk : aloFile.getMeshChunks()) {
            if (!meshChunk.isVisible()) continue;

            int boneIndex = meshChunk.getConstraintBoneIndex();
            Matrix4f boneTransform = getBoneWorldTransform(aloFile, boneIndex);

            for (SubMeshChunk subMesh : meshChunk.getMeshes()) {
                GLMeshData glMesh = convertSubMesh(subMesh, boneTransform);
                glMesh.setName(meshChunk.getName());
                glMeshes.add(glMesh);
            }
        }

        return glMeshes;
    }

    /**
     * Computes the world transform matrix of a bone including parent chain. If the index is invalid an identity matrix
     * is returned.
     *
     * @param aloFile   source file containing bone definitions
     * @param boneIndex index of the bone to compute
     *
     * @return world transform as a JOML Matrix4f
     */
    private static Matrix4f getBoneWorldTransform(AlamoObjectFile aloFile, int boneIndex) {
        if (boneIndex < 0 || boneIndex >= aloFile.getBones().size()) {
            return new Matrix4f().identity();
        }

        Bone bone = aloFile.getBones().get(boneIndex);
        Matrix4f localTransform = convertBoneMatrix(bone);

        if (bone.getParentIndex() > 0) {
            Matrix4f parentTransform = getBoneWorldTransform(aloFile, bone.getParentIndex());
            return parentTransform.mul(localTransform, new Matrix4f());
        }

        return localTransform;
    }

    /**
     * Converts a bone rotation/transform matrix from Direct3D (row-major) to OpenGL convention (column-major) by
     * transposing the 4x4 matrix.
     *
     * @param bone source bone containing a double[4][4] rotation matrix
     *
     * @return converted Matrix4f in OpenGL column-major layout
     */
    public static Matrix4f convertBoneMatrix(Bone bone) {
        double[][] d3dMatrix = bone.getRotationMatrix();

        if (d3dMatrix == null || d3dMatrix.length < 4) {
            // Fallback: Identity Matrix
            return new Matrix4f().identity();
        }

        // Direct3D (row-major) 192; OpenGL (column-major) by transposition
        Matrix4f glMatrix = new Matrix4f();

        // Transpose: rows become columns
        glMatrix.m00((float) d3dMatrix[0][0]);
        glMatrix.m10((float) d3dMatrix[0][1]);
        glMatrix.m20((float) d3dMatrix[0][2]);
        glMatrix.m30((float) d3dMatrix[0][3]);

        glMatrix.m01((float) d3dMatrix[1][0]);
        glMatrix.m11((float) d3dMatrix[1][1]);
        glMatrix.m21((float) d3dMatrix[1][2]);
        glMatrix.m31((float) d3dMatrix[1][3]);

        glMatrix.m02((float) d3dMatrix[2][0]);
        glMatrix.m12((float) d3dMatrix[2][1]);
        glMatrix.m22((float) d3dMatrix[2][2]);
        glMatrix.m32((float) d3dMatrix[2][3]);

        glMatrix.m03((float) d3dMatrix[3][0]);
        glMatrix.m13((float) d3dMatrix[3][1]);
        glMatrix.m23((float) d3dMatrix[3][2]);
        glMatrix.m33((float) d3dMatrix[3][3]);

        return glMatrix;
    }

    /**
     * Converts a single SubMeshChunk into GLMeshData. The method applies the provided bone transform to vertex
     * positions and recomputes normals. The method also performs a coordinate system swap required by this project:
     * converting from Epics' Z-up convention to the renderer's Y-up convention.
     *
     * @param subMesh       source sub-mesh data
     * @param boneTransform world-space transform to apply to vertex positions
     *
     * @return prepared GLMeshData instance
     */
    private static GLMeshData convertSubMesh(SubMeshChunk subMesh, Matrix4f boneTransform) {
        ArrayList<Vertice> vertices = subMesh.getVertices();
        ArrayList<Integer> indices = subMesh.getVerticesIndex();
        ArrayList<Point2D> uvMap = subMesh.getUVMap();

        int vertexCount = vertices.size();

        // Transform vertices with bone matrix
        float[] vertexData = new float[vertexCount * 3];
        Vector3f temp = new Vector3f();

        for (int i = 0; i < vertexCount; i++) {
            Vertice v = vertices.get(i);

            // Original position
            temp.set((float) v.getX(), (float) v.getY(), (float) v.getZ());

            // Transform by bone matrix
            boneTransform.transformPosition(temp);

            // Coordinate swap: convert from source Z-up to renderer Y-up
            vertexData[i * 3 + 0] = temp.x;   // X unchanged
            vertexData[i * 3 + 1] = -temp.z;   // Z -> Y (height)
            vertexData[i * 3 + 2] = temp.y;  // Y -> Z
        }

        // Normals (transformed, but without translation)
        float[] normalData = computeNormals(vertices, indices, boneTransform);

        // UV Coordinates
        float[] uvData = null;
        if (uvMap != null && !uvMap.isEmpty()) {
            uvData = new float[vertexCount * 2];

            for (int i = 0; i < vertexCount; i++) {
                if (i < uvMap.size()) {
                    Point2D uv = uvMap.get(i);
                    uvData[i * 2 + 0] = (float) uv.getX();
                    uvData[i * 2 + 1] = (float) uv.getY();
                } else {
                    uvData[i * 2 + 0] = 0.0f;
                    uvData[i * 2 + 1] = 0.0f;
                }
            }
        }

        // Indices
        int[] indexData = indices.stream().mapToInt(Integer::intValue).toArray();

        GLMeshData glMesh = new GLMeshData();
        glMesh.setVertices(vertexData);
        glMesh.setNormals(normalData);
        glMesh.setTexCoords(uvData);
        glMesh.setIndices(indexData);
        glMesh.setMaterialInfo(subMesh.getMaterialInfo());
        glMesh.setVisible(subMesh.isVisible());

        return glMesh;
    }

    /**
     * Computes per-vertex normals from indexed triangle lists. The algorithm accumulates face normals for each vertex
     * and then averages and normalizes the result. Bone/world transform is applied to vertex positions before normal
     * computation and the same coordinate-system swap as for positions is used.
     *
     * @param vertices      source vertex list
     * @param indices       triangle indices (3 per triangle)
     * @param boneTransform transform to apply to vertex positions
     *
     * @return float array with normalized normals (3 floats per vertex)
     */
    private static float[] computeNormals(ArrayList<Vertice> vertices, ArrayList<Integer> indices,
                                          Matrix4f boneTransform) {
        int vertexCount = vertices.size();
        float[] normals = new float[vertexCount * 3];
        int[] normalCounts = new int[vertexCount];

        Vector3f v0 = new Vector3f();
        Vector3f v1 = new Vector3f();
        Vector3f v2 = new Vector3f();
        Vector3f e1 = new Vector3f();
        Vector3f e2 = new Vector3f();
        Vector3f normal = new Vector3f();

        // For every triangle
        for (int i = 0; i < indices.size(); i += 3) {
            int i0 = indices.get(i);
            int i1 = indices.get(i + 1);
            int i2 = indices.get(i + 2);

            Vertice vert0 = vertices.get(i0);
            Vertice vert1 = vertices.get(i1);
            Vertice vert2 = vertices.get(i2);

            // Transform vertices
            v0.set((float) vert0.getX(), (float) vert0.getY(), (float) vert0.getZ());
            v1.set((float) vert1.getX(), (float) vert1.getY(), (float) vert1.getZ());
            v2.set((float) vert2.getX(), (float) vert2.getY(), (float) vert2.getZ());

            boneTransform.transformPosition(v0);
            boneTransform.transformPosition(v1);
            boneTransform.transformPosition(v2);

            // Coordinate swap here as well
            Vector3f v0Swapped = new Vector3f(v0.x, -v0.z, v0.y);
            Vector3f v1Swapped = new Vector3f(v1.x, -v1.z, v1.y);
            Vector3f v2Swapped = new Vector3f(v2.x, -v2.z, v2.y);

            // Edge vectors
            v1Swapped.sub(v0Swapped, e1);
            v2Swapped.sub(v0Swapped, e2);

            // Cross product -> face normal
            e1.cross(e2, normal);
            normal.normalize();

            // Add to vertices
            for (int idx : new int[]{i0, i1, i2}) {
                normals[idx * 3 + 0] += normal.x;
                normals[idx * 3 + 1] += normal.y;
                normals[idx * 3 + 2] += normal.z;
                normalCounts[idx]++;
            }
        }

        // Average and normalize per-vertex normals
        for (int i = 0; i < vertexCount; i++) {
            if (normalCounts[i] > 0) {
                float nx = normals[i * 3 + 0] / normalCounts[i];
                float ny = normals[i * 3 + 1] / normalCounts[i];
                float nz = normals[i * 3 + 2] / normalCounts[i];

                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);

                if (length > 0.0001f) {
                    normals[i * 3 + 0] = nx / length;
                    normals[i * 3 + 1] = ny / length;
                    normals[i * 3 + 2] = nz / length;
                }
            }
        }

        return normals;
    }
}

