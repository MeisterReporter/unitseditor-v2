package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

/**
 * Attaches another file, mostly a particle system, to a bone of the model. Chunk ID: 0x00000603
 */
public class ProxyChunk {

    private final AlamoChunk chunk;

    private String name;
    private int boneIndex;
    private boolean hidden;
    private boolean altDecreaseStayHidden;

    /**
     * @param chunk the chunk the proxy was read from, or null for a new one
     */
    public ProxyChunk(AlamoChunk chunk, String name, int boneIndex) {
        this.chunk = chunk;
        this.name = name;
        this.boneIndex = boneIndex;
    }

    public AlamoChunk getChunk() {
        return chunk;
    }

    /**
     * File name of the attached model or particle system, without extension. It may end with an ALT or LOD level.
     */
    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getBoneIndex() {
        return boneIndex;
    }

    public void setBoneIndex(int boneIndex) {
        this.boneIndex = boneIndex;
    }

    /**
     * Whether the proxy stays off until an animation or the game shows it.
     */
    public boolean isHidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    /**
     * Whether the proxy stays off when the model goes back to a lower ALT level.
     */
    public boolean isAltDecreaseStayHidden() {
        return altDecreaseStayHidden;
    }

    public void setAltDecreaseStayHidden(boolean altDecreaseStayHidden) {
        this.altDecreaseStayHidden = altDecreaseStayHidden;
    }

    @Override
    public String toString() {
        return "ProxyChunk[" + name + "]";
    }
}
