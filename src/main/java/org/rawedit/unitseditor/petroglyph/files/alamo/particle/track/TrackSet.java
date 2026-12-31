package org.rawedit.unitseditor.petroglyph.files.alamo.particle.track;

import java.util.List;

/**
 * Container for the seven particle animation tracks. Chunk ID: 0x00000001
 */
public class TrackSet {

    private ColorTrack red;
    private ColorTrack green;
    private ColorTrack blue;
    private ColorTrack alpha;
    private FloatTrack scale;
    private FloatTrack textureIndex;
    private FloatTrack rotationSpeed;

    public TrackSet() {
        this.red = new ColorTrack();
        this.green = new ColorTrack();
        this.blue = new ColorTrack();
        this.alpha = new ColorTrack();
        this.scale = new FloatTrack(20.0f, 20.0f, InterpolationType.LINEAR);
        this.textureIndex = new FloatTrack(0.0f, 0.0f, InterpolationType.STEP);
        this.rotationSpeed = new FloatTrack();
    }

    /**
     * All tracks in file order: red, green, blue, alpha, scale, texture index and rotation speed.
     */
    public List<Track<?>> all() {
        return List.of(red, green, blue, alpha, scale, textureIndex, rotationSpeed);
    }

    public ColorTrack getRed() {
        return red;
    }

    public void setRed(ColorTrack red) {
        this.red = red;
    }

    public ColorTrack getGreen() {
        return green;
    }

    public void setGreen(ColorTrack green) {
        this.green = green;
    }

    public ColorTrack getBlue() {
        return blue;
    }

    public void setBlue(ColorTrack blue) {
        this.blue = blue;
    }

    public ColorTrack getAlpha() {
        return alpha;
    }

    public void setAlpha(ColorTrack alpha) {
        this.alpha = alpha;
    }

    public FloatTrack getScale() {
        return scale;
    }

    public void setScale(FloatTrack scale) {
        this.scale = scale;
    }

    public FloatTrack getTextureIndex() {
        return textureIndex;
    }

    public void setTextureIndex(FloatTrack textureIndex) {
        this.textureIndex = textureIndex;
    }

    public FloatTrack getRotationSpeed() {
        return rotationSpeed;
    }

    public void setRotationSpeed(FloatTrack rotationSpeed) {
        this.rotationSpeed = rotationSpeed;
    }

    @Override
    public String toString() {
        return "TrackSet{" +
                "red=" + red +
                ", green=" + green +
                ", blue=" + blue +
                ", alpha=" + alpha +
                ", scale=" + scale +
                ", textureIndex=" + textureIndex +
                ", rotationSpeed=" + rotationSpeed +
                '}';
    }
}
