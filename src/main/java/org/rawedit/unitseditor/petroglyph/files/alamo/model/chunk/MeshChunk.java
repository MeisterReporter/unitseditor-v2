package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import java.util.ArrayList;

public class MeshChunk {

    private ArrayList<SubMeshChunk> meshes = new ArrayList<>();

    private String name = "";

    private int materialCount = 0;
    private int constraintBoneIndex = 0;

    private boolean visible;
    private boolean collision = false;

    public MeshChunk() {
        this.setVisible(true);
    }

    private void updateVisibility() {
        for (SubMeshChunk chunk : meshes) {
            chunk.setVisible(visible);
        }
    }

    public int getMaterialCount() {
        return materialCount;
    }

    public void setMaterialCount(int materialCount) {
        this.materialCount = materialCount;
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
        updateVisibility();
    }

    public boolean hasCollision() {
        return collision;
    }

    public void setCollision(boolean collision) {
        this.collision = collision;
    }

    public void addSubMesh(SubMeshChunk subMesh) {
        this.meshes.add(subMesh);
        updateVisibility();
    }

    public ArrayList<SubMeshChunk> getMeshes() {
        return meshes;
    }

    public void setMeshes(ArrayList<SubMeshChunk> meshes) {
        this.meshes = meshes;
        updateVisibility();
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        for (SubMeshChunk chunk : meshes) {
            chunk.setName(this.name);
        }
    }

    public int getConstraintBoneIndex() {
        return constraintBoneIndex;
    }

    public void setConstraintBoneIndex(int constraintBoneIndex) {
        this.constraintBoneIndex = constraintBoneIndex;
    }

}
