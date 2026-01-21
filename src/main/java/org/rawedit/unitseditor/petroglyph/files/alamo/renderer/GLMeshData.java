package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.unitseditor.petroglyph.files.alamo.chunk.MaterialInfo;

/**
 * OpenGL-kompatible Mesh-Daten
 */
public class GLMeshData {
    private float[] vertices;
    private float[] normals;
    private float[] texCoords;
    private int[] indices;
    
    private String name;
    private MaterialInfo materialInfo;
    
    // Getters & Setters
    public float[] getVertices() {
        return vertices;
    }
    
    public void setVertices(float[] vertices) {
        this.vertices = vertices;
    }
    
    public float[] getNormals() {
        return normals;
    }
    
    public void setNormals(float[] normals) {
        this.normals = normals;
    }
    
    public float[] getTexCoords() {
        return texCoords;
    }
    
    public void setTexCoords(float[] texCoords) {
        this.texCoords = texCoords;
    }
    
    public int[] getIndices() {
        return indices;
    }
    
    public void setIndices(int[] indices) {
        this.indices = indices;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }
    
    public void setMaterialInfo(MaterialInfo materialInfo) {
        this.materialInfo = materialInfo;
    }
}