package org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer;

import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MaterialInfo;

/**
 * Container for mesh data prepared for OpenGL upload.
 * <p>
 * Stores interleavable arrays for vertices, normals, texture coordinates, and indices as primitive arrays. This class
 * is used as an intermediate representation before creating a GPU-resident GLMesh.
 */
public class GLMeshData {
    private boolean isVisible;

    private float[] vertices;
    private float[] normals;
    private float[] texCoords;
    private int[] indices;

    private String name;
    private MaterialInfo materialInfo;

    // Getters & Setters

    /**
     * Returns vertex position array (3 floats per vertex: x,y,z).
     */
    public float[] getVertices() {
        return vertices;
    }

    /**
     * Sets vertex position array (3 floats per vertex: x,y,z).
     */
    public void setVertices(float[] vertices) {
        this.vertices = vertices;
    }

    /**
     * Returns normal array (3 floats per vertex: nx,ny,nz).
     */
    public float[] getNormals() {
        return normals;
    }

    /**
     * Sets normal array (3 floats per vertex: nx,ny,nz).
     */
    public void setNormals(float[] normals) {
        this.normals = normals;
    }

    /**
     * Returns texture coordinates (2 floats per vertex: u,v) or null.
     */
    public float[] getTexCoords() {
        return texCoords;
    }

    /**
     * Sets texture coordinates (2 floats per vertex: u,v).
     */
    public void setTexCoords(float[] texCoords) {
        this.texCoords = texCoords;
    }

    /**
     * Returns triangle indices (3 integers per triangle) or null for non-indexed geometry.
     */
    public int[] getIndices() {
        return indices;
    }

    /**
     * Sets triangle indices (3 integers per triangle).
     */
    public void setIndices(int[] indices) {
        this.indices = indices;
    }

    /**
     * Optional human-readable mesh name.
     */
    public String getName() {
        return name;
    }

    /**
     * Sets optional mesh name.
     */
    public void setName(String name) {
        this.name = name;
    }

    /**
     * Material information parsed from the ALO file (can be null).
     */
    public MaterialInfo getMaterialInfo() {
        return materialInfo;
    }

    /**
     * Sets material info for this mesh.
     */
    public void setMaterialInfo(MaterialInfo materialInfo) {
        this.materialInfo = materialInfo;
    }

    /**
     * Returns visibility flag parsed from the source mesh chunk.
     */
    public boolean isVisible() {
        return isVisible;
    }

    /**
     * Sets visibility flag.
     */
    public void setVisible(boolean visible) {
        isVisible = visible;
    }
}