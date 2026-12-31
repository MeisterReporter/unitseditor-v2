package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

import java.util.ArrayList;

public class MeshChunk {

    private ArrayList<SubMeshChunk> meshes = new ArrayList<>();

    private String name = "";

    private AlamoChunk chunk;

    private int materialCount = 0;
    private int constraintBoneIndex = -1;

    private float[] boundsMin = new float[3];
    private float[] boundsMax = new float[3];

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

    /**
     * Whether the mesh is drawn. The game hides a mesh only because of this flag.
     */
    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
        updateVisibility();
    }

    /**
     * Whether the mesh takes part in collision tests. That says nothing about its visibility, the visible hull of most
     * ships has the flag as well.
     */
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

    /**
     * Index of the bone the mesh hangs on, -1 if it is not connected to one.
     */
    public int getConstraintBoneIndex() {
        return constraintBoneIndex;
    }

    public void setConstraintBoneIndex(int constraintBoneIndex) {
        this.constraintBoneIndex = constraintBoneIndex;
    }

    /**
     * The chunk the mesh was read from, or null.
     */
    public AlamoChunk getChunk() {
        return chunk;
    }

    public void setChunk(AlamoChunk chunk) {
        this.chunk = chunk;
    }

    /**
     * Lowest corner of the bounding box, in the space of the mesh's bone.
     */
    public float[] getBoundsMin() {
        return boundsMin;
    }

    public float[] getBoundsMax() {
        return boundsMax;
    }

    public void setBounds(float[] min, float[] max) {
        this.boundsMin = min;
        this.boundsMax = max;
    }

    public int getVertexCount() {
        return meshes.stream().mapToInt(SubMeshChunk::getVertexCount).sum();
    }

    public int getTriangleCount() {
        return meshes.stream().mapToInt(SubMeshChunk::getTriangleCount).sum();
    }

    @Override
    public String toString() {
        return "MeshChunk[" + name + "]";
    }
}
