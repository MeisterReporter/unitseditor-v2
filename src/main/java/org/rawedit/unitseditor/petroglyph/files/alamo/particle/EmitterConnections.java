package org.rawedit.unitseditor.petroglyph.files.alamo.particle;

/**
 * Defines connections between emitters for birth and death events. Chunk ID: 0x00000036
 */
public class EmitterConnections {

    private int deathEmitterIndex;
    private int birthEmitterIndex;

    public EmitterConnections() {
        this.deathEmitterIndex = -1;
        this.birthEmitterIndex = -1;
    }

    public int getDeathEmitterIndex() {
        return deathEmitterIndex;
    }

    public void setDeathEmitterIndex(int deathEmitterIndex) {
        this.deathEmitterIndex = deathEmitterIndex;
    }

    public boolean hasDeathEmitter() {
        return deathEmitterIndex >= 0;
    }

    public int getBirthEmitterIndex() {
        return birthEmitterIndex;
    }

    public void setBirthEmitterIndex(int birthEmitterIndex) {
        this.birthEmitterIndex = birthEmitterIndex;
    }

    public boolean hasBirthEmitter() {
        return birthEmitterIndex >= 0;
    }

    @Override
    public String toString() {
        return String.format("EmitterConnections[death=%d, birth=%d]",
                deathEmitterIndex, birthEmitterIndex);
    }
}
