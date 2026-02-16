package org.rawedit.unitseditor.petroglyph.files.alamo.particle;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents an Alamo Particle File (.alo) for Empire at War / Forces of Corruption. Container chunk ID: 0x00000900
 */
public class ParticleFile {

    private String name;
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

    public void removeEmitter(ParticleEmitter emitter) {
        this.emitters.remove(emitter);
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
