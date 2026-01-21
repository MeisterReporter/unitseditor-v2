package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;

import java.util.ArrayList;
import java.util.List;

/**
 * OpenGL Model mit mehreren Meshes
 */
public class GLModel {
    
    private List<GLMesh> meshes = new ArrayList<>();
    private String name;
    
    /**
     * Lädt ALO-File und konvertiert zu OpenGL
     */
    public static GLModel loadFromAlo(AlamoObjectFile aloFile) {
        GLModel model = new GLModel();
        
        // Konvertiere ALO → OpenGL Format
        List<GLMeshData> meshDataList = AloToGLConverter.convertModel(aloFile);
        
        // Erstelle GPU-Meshes
        for (GLMeshData meshData : meshDataList) {
            GLMesh glMesh = new GLMesh(meshData);
            model.meshes.add(glMesh);
        }
        
        return model;
    }
    
    /**
     * Rendert alle Meshes
     */
    public void render() {
        for (GLMesh mesh : meshes) {
            mesh.render();
        }
    }
    
    /**
     * Cleanup
     */
    public void cleanup() {
        for (GLMesh mesh : meshes) {
            mesh.cleanup();
        }
        meshes.clear();
    }
    
    public List<GLMesh> getMeshes() {
        return meshes;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
}