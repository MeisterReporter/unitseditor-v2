package org.rawedit.unitseditor.petroglyph.files.alamo.particle;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunkFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents an Alamo Particle File (.alo) for Empire at War / Forces of Corruption. Container chunk ID: 0x00000900
 */
public class ParticleFile {

    private AlamoChunkFile chunks;

    private String name = "";
    private int id;
    private boolean persist;
    private List<ParticleEmitter> emitters;

    public ParticleFile() {
        this.emitters = new ArrayList<>();
    }

    public ParticleFile(String name, int id, boolean persist) {
        this.name = name;
        this.id = id;
        this.persist = persist;
        this.emitters = new ArrayList<>();
    }

    /**
     * The chunks the file was read from, or null for a new one. They never change, the writer works on a copy.
     */
    public AlamoChunkFile getChunks() {
        return chunks;
    }

    public void setChunks(AlamoChunkFile chunks) {
        this.chunks = chunks;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public boolean isPersist() {
        return persist;
    }

    public void setPersist(boolean persist) {
        this.persist = persist;
    }

    public List<ParticleEmitter> getEmitters() {
        return emitters;
    }

    public void addEmitter(ParticleEmitter emitter) {
        this.emitters.add(emitter);
    }

    /**
     * Adds an emitter in front of another one. Connections keep pointing to the same emitters.
     */
    public void insertEmitter(int index, ParticleEmitter emitter) {
        for (ParticleEmitter other : emitters) {
            EmitterConnections connections = other.getConnections();
            if (connections.getDeathEmitterIndex() >= index) {
                connections.setDeathEmitterIndex(connections.getDeathEmitterIndex() + 1);
            }
            if (connections.getBirthEmitterIndex() >= index) {
                connections.setBirthEmitterIndex(connections.getBirthEmitterIndex() + 1);
            }
        }
        this.emitters.add(index, emitter);
        updateIndices();
    }

    /**
     * Removes an emitter. Connections to it end, all others keep pointing to the same emitters.
     */
    public void removeEmitter(ParticleEmitter emitter) {
        int index = this.emitters.indexOf(emitter);
        if (index < 0) return;
        this.emitters.remove(index);
        for (ParticleEmitter other : emitters) {
            EmitterConnections connections = other.getConnections();
            connections.setDeathEmitterIndex(indexWithout(connections.getDeathEmitterIndex(), index));
            connections.setBirthEmitterIndex(indexWithout(connections.getBirthEmitterIndex(), index));
        }
        updateIndices();
    }

    /**
     * The emitters and how they are connected at one moment.
     */
    public record Arrangement(List<ParticleEmitter> emitters, List<int[]> connections) {
    }

    /**
     * Remembers the emitters and their connections, to come back to them with {@link #restore}.
     */
    public Arrangement getArrangement() {
        return new Arrangement(List.copyOf(emitters), emitters.stream()
                .map(ParticleEmitter::getConnections)
                .map(connections -> new int[]{connections.getDeathEmitterIndex(), connections.getBirthEmitterIndex()})
                .toList());
    }

    public void restore(Arrangement arrangement) {
        emitters.clear();
        emitters.addAll(arrangement.emitters());
        for (int i = 0; i < emitters.size(); i++) {
            emitters.get(i).getConnections().setDeathEmitterIndex(arrangement.connections().get(i)[0]);
            emitters.get(i).getConnections().setBirthEmitterIndex(arrangement.connections().get(i)[1]);
        }
        updateIndices();
    }

    private static int indexWithout(int index, int removed) {
        if (index == removed) return -1;
        return index > removed ? index - 1 : index;
    }

    /**
     * Every emitter knows its own index.
     */
    private void updateIndices() {
        for (int i = 0; i < emitters.size(); i++) {
            emitters.get(i).getProperties().setIndex(i);
        }
    }

    public int getEmitterCount() {
        return emitters.size();
    }

    @Override
    public String toString() {
        return String.format("ParticleFile[name=%s, id=%d, emitters=%d, persist=%b]",
                name, id, emitters.size(), persist);
    }
}
