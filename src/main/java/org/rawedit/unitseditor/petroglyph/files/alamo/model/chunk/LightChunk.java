package org.rawedit.unitseditor.petroglyph.files.alamo.model.chunk;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;

/**
 * A light source of a model. Chunk ID: 0x00001300
 */
public class LightChunk {

    private AlamoChunk chunk;

    private String name = "";
    private int constraintBoneIndex = -1;

    private int type;
    private float[] color = {1, 1, 1};
    private float intensity = 1;
    private float farAttenuationEnd;
    private float farAttenuationStart;
    private float hotspotSize;
    private float falloffSize;

    /**
     * The chunk the light was read from, or null.
     */
    public AlamoChunk getChunk() {
        return chunk;
    }

    public void setChunk(AlamoChunk chunk) {
        this.chunk = chunk;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * Index of the bone the light hangs on, -1 if it is not connected to one.
     */
    public int getConstraintBoneIndex() {
        return constraintBoneIndex;
    }

    public void setConstraintBoneIndex(int constraintBoneIndex) {
        this.constraintBoneIndex = constraintBoneIndex;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    /**
     * Red, green and blue, 1 is full brightness.
     */
    public float[] getColor() {
        return color;
    }

    public void setColor(float[] color) {
        this.color = color;
    }

    public float getIntensity() {
        return intensity;
    }

    public void setIntensity(float intensity) {
        this.intensity = intensity;
    }

    /**
     * Distance at which the light has faded away.
     */
    public float getFarAttenuationEnd() {
        return farAttenuationEnd;
    }

    public void setFarAttenuationEnd(float farAttenuationEnd) {
        this.farAttenuationEnd = farAttenuationEnd;
    }

    /**
     * Distance at which the light starts to fade.
     */
    public float getFarAttenuationStart() {
        return farAttenuationStart;
    }

    public void setFarAttenuationStart(float farAttenuationStart) {
        this.farAttenuationStart = farAttenuationStart;
    }

    public float getHotspotSize() {
        return hotspotSize;
    }

    public void setHotspotSize(float hotspotSize) {
        this.hotspotSize = hotspotSize;
    }

    public float getFalloffSize() {
        return falloffSize;
    }

    public void setFalloffSize(float falloffSize) {
        this.falloffSize = falloffSize;
    }

    @Override
    public String toString() {
        return "LightChunk[" + name + "]";
    }
}
