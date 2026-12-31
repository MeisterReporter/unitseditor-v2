package org.rawedit.unitseditor.petroglyph.files.alamo.particle;

import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoChunk;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoWriter;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.EmitterProperties;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties.PropertyGroupSet;
import org.rawedit.unitseditor.petroglyph.files.alamo.particle.track.TrackSet;

/**
 * Represents a single particle emitter within a particle system. Container chunk ID: 0x00000700
 */
public class ParticleEmitter {

    private AlamoChunk chunk;

    private String name = "";
    private String colorTexture = "p_particle_master.tga";
    private String bumpDepthTexture = "p_particle_depth_master.tga";
    private EmitterProperties properties;
    private PropertyGroupSet propertyGroups;
    private TrackSet tracks;
    private EmitterConnections connections;

    public ParticleEmitter() {
        this.properties = new EmitterProperties();
        this.propertyGroups = new PropertyGroupSet();
        this.tracks = new TrackSet();
        this.connections = new EmitterConnections();
    }

    /**
     * The chunk the emitter was read from, or null for a new one. It never changes, the writer works on a copy.
     */
    public AlamoChunk getChunk() {
        return chunk;
    }

    public void setChunk(AlamoChunk chunk) {
        this.chunk = chunk;
    }

    /**
     * Makes an independent copy, including everything of the file that has no meaning to us.
     */
    public ParticleEmitter copy() {
        return AlamoParser.readEmitter(AlamoWriter.writeEmitter(this));
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getColorTexture() {
        return colorTexture;
    }

    public void setColorTexture(String colorTexture) {
        this.colorTexture = colorTexture;
    }

    public String getBumpDepthTexture() {
        return bumpDepthTexture;
    }

    public void setBumpDepthTexture(String bumpDepthTexture) {
        this.bumpDepthTexture = bumpDepthTexture;
    }

    public EmitterProperties getProperties() {
        return properties;
    }

    public void setProperties(EmitterProperties properties) {
        this.properties = properties;
    }

    public PropertyGroupSet getPropertyGroups() {
        return propertyGroups;
    }

    public void setPropertyGroups(PropertyGroupSet propertyGroups) {
        this.propertyGroups = propertyGroups;
    }

    public TrackSet getTracks() {
        return tracks;
    }

    public void setTracks(TrackSet tracks) {
        this.tracks = tracks;
    }

    public EmitterConnections getConnections() {
        return connections;
    }

    public void setConnections(EmitterConnections connections) {
        this.connections = connections;
    }

    @Override
    public String toString() {
        return String.format("ParticleEmitter[name=%s, texture=%s]", name, colorTexture);
    }
}
