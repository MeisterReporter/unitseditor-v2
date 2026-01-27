package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.rawedit.unitseditor.petroglyph.files.alamo.file.AlamoObjectFile;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * OpenGL model composed of multiple GLMesh instances.
 *
 * Provides helpers to build a GLModel from an AlamoObjectFile and to render
 * and clean up all associated meshes.
 */
public class GLModel {
    
    private List<GLMesh> meshes = new ArrayList<>();
    private String name;
    
    /**
     * Loads a GLModel from a parsed ALO file. This converts source geometry
     * into GLMeshData and then creates GPU-resident GLMesh objects.
     *
     * @param aloFile parsed ALO file
     * @param dataDirectory base directory used for material/texture lookup
     * @return constructed GLModel
     */
    public static GLModel loadFromAlo(AlamoObjectFile aloFile, File dataDirectory) {
        GLModel model = new GLModel();
        
        // Convert ALO -> OpenGL format
        List<GLMeshData> meshDataList = AloToGLConverter.convertModel(aloFile);
        
        // Create GPU meshes
        for (GLMeshData meshData : meshDataList) {
            GLMesh glMesh = new GLMesh(meshData, dataDirectory);
            model.meshes.add(glMesh);
        }
        
        return model;
    }
    
    /**
     * Renders all meshes contained in this model.
     */
    public void render() {
        for (GLMesh mesh : meshes) {
            if (!mesh.isVisible()) continue;
            mesh.render();
        }
    }
    
    /**
     * Releases GPU resources for all meshes in the model.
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