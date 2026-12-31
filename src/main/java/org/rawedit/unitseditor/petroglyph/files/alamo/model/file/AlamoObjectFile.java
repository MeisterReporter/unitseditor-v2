package org.rawedit.unitseditor.petroglyph.files.alamo.model.file;

import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.LightChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.MeshChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk.ProxyChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;

import java.util.ArrayList;
import java.util.List;

/**
 * An Alamo model (.alo): a skeleton, meshes, lights and proxies, which are other files attached to bones.
 */
public class AlamoObjectFile {

    private ArrayList<Bone> bones = new ArrayList<>();

    private ArrayList<MeshChunk> meshChunks = new ArrayList<>();

    private final List<LightChunk> lights = new ArrayList<>();
    private final List<ProxyChunk> proxies = new ArrayList<>();

    /**
     * Meshes and lights in file order. Connections address them by their index in this list.
     */
    private final List<Object> objects = new ArrayList<>();

    private AlamoChunkFile chunks;

    /**
     * The chunks the model was read from. They never change, the writer works on a copy.
     */
    public AlamoChunkFile getChunks() {
        return chunks;
    }

    public void setChunks(AlamoChunkFile chunks) {
        this.chunks = chunks;
    }

    public ArrayList<Bone> getBones() {
        return bones;
    }

    public void setBones(ArrayList<Bone> bones) {
        this.bones = bones;
    }

    public void addBoneCollection(ArrayList<Bone> bones) {
        this.bones.addAll(bones);
    }

    /**
     * @return the bone with the given index, or null
     */
    public Bone getBone(int index) {
        return index >= 0 && index < bones.size() ? bones.get(index) : null;
    }

    public void addMesh(MeshChunk mesh) {
        this.meshChunks.add(mesh);
        this.objects.add(mesh);
    }

    public ArrayList<MeshChunk> getMeshChunks() {
        return meshChunks;
    }

    public void setMeshChunks(ArrayList<MeshChunk> meshChunks) {
        this.meshChunks = meshChunks;
    }

    public void addLight(LightChunk light) {
        this.lights.add(light);
        this.objects.add(light);
    }

    public List<LightChunk> getLights() {
        return lights;
    }

    /**
     * Meshes and lights in file order.
     */
    public List<Object> getObjects() {
        return objects;
    }

    public List<ProxyChunk> getProxies() {
        return proxies;
    }

    public int getVertexCount() {
        return meshChunks.stream().mapToInt(MeshChunk::getVertexCount).sum();
    }

    public int getTriangleCount() {
        return meshChunks.stream().mapToInt(MeshChunk::getTriangleCount).sum();
    }
}
