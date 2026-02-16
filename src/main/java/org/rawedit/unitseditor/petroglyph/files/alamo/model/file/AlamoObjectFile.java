package org.rawedit.unitseditor.petroglyph.files.alamo.model.file;

import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;

import java.util.ArrayList;

public class AlamoObjectFile {

    private ArrayList<Bone> bones = new ArrayList<>();

    private ArrayList<MeshChunk> meshChunks = new ArrayList<>();

    public ArrayList<Bone> getBones() {
        return bones;
    }

    public void setBones(ArrayList<Bone> bones) {
        this.bones = bones;
    }

    public void addBoneCollection(ArrayList<Bone> bones) {
        this.bones.addAll(bones);
    }

    public void addMesh(MeshChunk mesh) {
        this.meshChunks.add(mesh);
    }

    public ArrayList<MeshChunk> getMeshChunks() {
        return meshChunks;
    }

    public void setMeshChunks(ArrayList<MeshChunk> meshChunks) {
        this.meshChunks = meshChunks;
    }

}
