package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import javafx.geometry.Point2D;
import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.SubMeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.vertice.Vertice;

import java.util.ArrayList;
import java.util.List;

/**
 * Konvertiert ALO-Daten in OpenGL-kompatibles Format
 */
public class AloToGLConverter {
    
    /**
     * Konvertiert komplettes ALO-Model
     */
    public static List<GLMeshData> convertModel(AlamoObjectFile aloFile) {
        List<GLMeshData> glMeshes = new ArrayList<>();
        
        for (MeshChunk meshChunk : aloFile.getMeshChunks()) {
            if (!meshChunk.isVisible()) continue;
            
            for (SubMeshChunk subMesh : meshChunk.getMeshes()) {
                if (!subMesh.isVisible()) continue;
                
                GLMeshData glMesh = convertSubMesh(subMesh);
                glMesh.setName(meshChunk.getName());
                glMeshes.add(glMesh);
            }
        }
        
        return glMeshes;
    }
    
    /**
     * Konvertiert einen einzelnen SubMesh
     */
    private static GLMeshData convertSubMesh(SubMeshChunk subMesh) {
        ArrayList<Vertice> vertices = subMesh.getVertices();
        ArrayList<Integer> indices = subMesh.getVerticesIndex();
        ArrayList<Point2D> uvMap = subMesh.getUVMap();
        
        int vertexCount = vertices.size();
        
        // Vertices (XYZ)
        float[] vertexData = new float[vertexCount * 3];
        for (int i = 0; i < vertexCount; i++) {
            Vertice v = vertices.get(i);
            vertexData[i * 3 + 0] = (float) v.getX();
            vertexData[i * 3 + 1] = (float) v.getY();
            vertexData[i * 3 + 2] = (float) v.getZ();
        }
        
        // Normals (berechnet aus Vertices wenn nicht vorhanden)
        float[] normalData = computeNormals(vertices, indices);
        
        // UV Coordinates
        float[] uvData = null;
        if (uvMap != null && !uvMap.isEmpty()) {
            uvData = new float[vertexCount * 2];
            
            // UV-Map auf Vertices mappen
            for (int i = 0; i < vertexCount; i++) {
                if (i < uvMap.size()) {
                    Point2D uv = uvMap.get(i);
                    uvData[i * 2 + 0] = (float) uv.getX();
                    uvData[i * 2 + 1] = (float) uv.getY();
                } else {
                    // Fallback wenn UV fehlt
                    uvData[i * 2 + 0] = 0.0f;
                    uvData[i * 2 + 1] = 0.0f;
                }
            }
        }
        
        // Indices zu int[] konvertieren
        int[] indexData = indices.stream().mapToInt(Integer::intValue).toArray();
        
        GLMeshData glMesh = new GLMeshData();
        glMesh.setVertices(vertexData);
        glMesh.setNormals(normalData);
        glMesh.setTexCoords(uvData);
        glMesh.setIndices(indexData);
        glMesh.setMaterialInfo(subMesh.getMaterialInfo());
        
        return glMesh;
    }
    
    /**
     * Berechnet Normals aus Vertices und Indices (Flat Shading)
     */
    private static float[] computeNormals(ArrayList<Vertice> vertices, ArrayList<Integer> indices) {
        int vertexCount = vertices.size();
        float[] normals = new float[vertexCount * 3];
        int[] normalCounts = new int[vertexCount]; // Für Averaging
        
        // Für jedes Triangle
        for (int i = 0; i < indices.size(); i += 3) {
            int i0 = indices.get(i);
            int i1 = indices.get(i + 1);
            int i2 = indices.get(i + 2);
            
            Vertice v0 = vertices.get(i0);
            Vertice v1 = vertices.get(i1);
            Vertice v2 = vertices.get(i2);
            
            // Edge vectors
            float e1x = (float) (v1.getX() - v0.getX());
            float e1y = (float) (v1.getY() - v0.getY());
            float e1z = (float) (v1.getZ() - v0.getZ());
            
            float e2x = (float) (v2.getX() - v0.getX());
            float e2y = (float) (v2.getY() - v0.getY());
            float e2z = (float) (v2.getZ() - v0.getZ());
            
            // Cross product = Face Normal
            float nx = e1y * e2z - e1z * e2y;
            float ny = e1z * e2x - e1x * e2z;
            float nz = e1x * e2y - e1y * e2x;
            
            // Normalize
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length > 0.0001f) {
                nx /= length;
                ny /= length;
                nz /= length;
            }
            
            // Add to all 3 vertices
            for (int idx : new int[]{i0, i1, i2}) {
                normals[idx * 3 + 0] += nx;
                normals[idx * 3 + 1] += ny;
                normals[idx * 3 + 2] += nz;
                normalCounts[idx]++;
            }
        }
        
        // Average normals
        for (int i = 0; i < vertexCount; i++) {
            if (normalCounts[i] > 0) {
                float count = normalCounts[i];
                normals[i * 3 + 0] /= count;
                normals[i * 3 + 1] /= count;
                normals[i * 3 + 2] /= count;
                
                // Normalize
                float nx = normals[i * 3 + 0];
                float ny = normals[i * 3 + 1];
                float nz = normals[i * 3 + 2];
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                
                if (length > 0.0001f) {
                    normals[i * 3 + 0] /= length;
                    normals[i * 3 + 1] /= length;
                    normals[i * 3 + 2] /= length;
                }
            }
        }
        
        return normals;
    }
}